package com.corebank;

import com.corebank.web.Site;
import com.corebank.web.WebServer;
import java.io.File;

/**
 * Arranque: java com.corebank.CoreMain [puerto] [carpeta-web] [archivo-datos]
 * Por defecto: 8080, ./web, ./core.dat. Si el archivo no existe se crea con datos demo.
 */
public class CoreMain {

    public static void main(String[] args) throws Exception {
        int port = (args.length > 0) ? Integer.parseInt(args[0]) : 8080;
        File webRoot = new File(args.length > 1 ? args[1] : "web");
        File dataFile = new File(args.length > 2 ? args[2] : "core.dat");

        CoreSystem core;
        if (dataFile.exists()) {
            core = CoreSystem.load(dataFile);
            System.out.println("Estado cargado de " + dataFile);
        } else {
            core = new CoreSystem();
            core.seedDemo();
            core.save(dataFile);
            System.out.println("Estado nuevo con datos demo en " + dataFile);
        }
        if (!webRoot.isDirectory()) {
            System.err.println("No existe la carpeta web: " + webRoot);
            System.exit(2);
        }
        System.out.println("Usuarios demo: admin/admin1234, cajero1/caja1234, cajero2/caja5678");
        new WebServer(port, webRoot, new Site(core, dataFile)).serve();
    }
}
