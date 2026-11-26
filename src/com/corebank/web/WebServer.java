package com.corebank.web;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Hashtable;
import java.util.Vector;

/**
 * Servidor HTTP/1.0 minimo (un hilo por conexion, sin keep-alive).
 * Las paginas las genera Site; css e imagenes se sirven desde webRoot.
 */
public class WebServer {
    private static final int MAX_BODY = 64 * 1024;
    private static final int MAX_LINE = 8192;
    private static final int MAX_HEADERS = 100;

    private final int port;
    private final File webRoot;
    private final Site site;

    public WebServer(int port, File webRoot, Site site) {
        this.port = port;
        this.webRoot = webRoot;
        this.site = site;
    }

    /** Bloquea aceptando conexiones. */
    public void serve() throws IOException {
        ServerSocket server = new ServerSocket(port);
        System.out.println("Escuchando en http://localhost:" + port + "/");
        while (true) {
            final Socket socket = server.accept();
            Thread t = new Thread(new Runnable() {
                public void run() {
                    handle(socket);
                }
            });
            t.start();
        }
    }

    private void handle(Socket socket) {
        try {
            socket.setSoTimeout(15000);
            InputStream in = new BufferedInputStream(socket.getInputStream());
            HttpResponse response;
            try {
                HttpRequest request = readRequest(in);
                if (request == null) {
                    return;
                }
                response = route(request);
            } catch (BadRequest e) {
                response = HttpResponse.text(e.status, e.getMessage());
            }
            write(socket.getOutputStream(), response);
        } catch (IOException e) {
            // cliente desconectado o tiempo agotado
        } finally {
            try {
                socket.close();
            } catch (IOException e) {
                // nada
            }
        }
    }

    private HttpResponse route(HttpRequest req) {
        String path = req.getPath();
        boolean isStatic = path.startsWith("/css/") || path.startsWith("/images/");
        if (!isStatic) {
            return site.handle(req);
        }
        if (!req.getMethod().equals("GET") && !req.getMethod().equals("HEAD")) {
            return HttpResponse.text(405, "Metodo no permitido");
        }
        return staticFile(path);
    }

    private HttpResponse staticFile(String path) {
        if (path.indexOf("..") >= 0 || path.indexOf('\\') >= 0 || path.indexOf('\0') >= 0
                || !path.startsWith("/")) {
            return HttpResponse.text(403, "Ruta no permitida");
        }
        File f = new File(webRoot, path.substring(1));
        if (!f.exists() || f.isDirectory()) {
            return HttpResponse.text(404, "No encontrado");
        }
        try {
            byte[] data = readFile(f);
            return new HttpResponse(200, contentType(f.getName()), data);
        } catch (IOException e) {
            return HttpResponse.text(500, "No se pudo leer el archivo");
        }
    }

    private static byte[] readFile(File f) throws IOException {
        InputStream in = new FileInputStream(f);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf, 0, buf.length)) != -1) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    private static String contentType(String name) {
        String n = name.toLowerCase();
        if (n.endsWith(".css")) {
            return "text/css";
        }
        if (n.endsWith(".gif")) {
            return "image/gif";
        }
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        return "application/octet-stream";
    }

    // ------------------------------------------------------------------

    private static class BadRequest extends IOException {
        final int status;

        BadRequest(int status, String message) {
            super(message);
            this.status = status;
        }
    }

    private static String readLine(InputStream in) throws IOException {
        StringBuffer sb = new StringBuffer();
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') {
                return sb.toString();
            }
            if (c != '\r') {
                sb.append((char) c);
            }
            if (sb.length() > MAX_LINE) {
                throw new BadRequest(400, "Linea demasiado larga");
            }
        }
        return (sb.length() == 0) ? null : sb.toString();
    }

    private static HttpRequest readRequest(InputStream in) throws IOException {
        String line = readLine(in);
        if (line == null || line.length() == 0) {
            return null;
        }
        int a = line.indexOf(' ');
        int b = line.lastIndexOf(' ');
        if (a < 0 || b <= a) {
            throw new BadRequest(400, "Peticion mal formada");
        }
        String method = line.substring(0, a);
        String target = line.substring(a + 1, b);
        int q = target.indexOf('?');
        String path = (q < 0) ? target : target.substring(0, q);
        String query = (q < 0) ? "" : target.substring(q + 1);

        Hashtable headers = new Hashtable();
        int count = 0;
        while (true) {
            String h = readLine(in);
            if (h == null || h.length() == 0) {
                break;
            }
            if (++count > MAX_HEADERS) {
                throw new BadRequest(400, "Demasiadas cabeceras");
            }
            int colon = h.indexOf(':');
            if (colon > 0) {
                headers.put(h.substring(0, colon).trim().toLowerCase(),
                        h.substring(colon + 1).trim());
            }
        }

        String body = "";
        String len = (String) headers.get("content-length");
        if (len != null) {
            int n;
            try {
                n = Integer.parseInt(len);
            } catch (NumberFormatException e) {
                throw new BadRequest(400, "Content-Length invalido");
            }
            if (n < 0 || n > MAX_BODY) {
                throw new BadRequest(413, "Cuerpo demasiado grande");
            }
            byte[] data = new byte[n];
            int off = 0;
            while (off < n) {
                int r = in.read(data, off, n - off);
                if (r < 0) {
                    throw new BadRequest(400, "Cuerpo incompleto");
                }
                off += r;
            }
            body = new String(data, 0, n, "ISO8859_1");
        }
        Hashtable params = Form.parse(query);
        String type = (String) headers.get("content-type");
        if (type != null && type.toLowerCase().startsWith("application/x-www-form-urlencoded")) {
            Hashtable fromBody = Form.parse(body);
            java.util.Enumeration keys = fromBody.keys();
            while (keys.hasMoreElements()) {
                Object k = keys.nextElement();
                params.put(k, fromBody.get(k));
            }
        }
        return new HttpRequest(method, path, headers, params);
    }

    private static void write(OutputStream out, HttpResponse r) throws IOException {
        byte[] body = r.getBody();
        String head = "HTTP/1.0 " + r.getStatus() + " " + HttpResponse.reason(r.getStatus())
                + "\r\nContent-Type: " + r.getContentType()
                + "\r\nContent-Length: " + body.length
                + "\r\nPragma: no-cache"
                + "\r\nConnection: close";
        Vector extra = r.getHeaders();
        for (int i = 0; i < extra.size(); i++) {
            head = head + "\r\n" + (String) extra.elementAt(i);
        }
        head = head + "\r\n\r\n";
        out.write(head.getBytes("ISO8859_1"));
        out.write(body);
        out.flush();
    }
}
