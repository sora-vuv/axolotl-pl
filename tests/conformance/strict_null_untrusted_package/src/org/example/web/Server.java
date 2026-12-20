package org.example.web;

public class Server {

    public static Server create(int port) {
        return new Server();
    }

    public void route(String path, Handler handler) {
    }

    public String name() {
        return "server";
    }
}
