package app;

public abstract class Service {
    public int count() {
        return 0;
    }

    public void check(String request) {
        System.out.println("unimplemented check " + request);
    }

    public void handles(String request) {
        System.out.println("unimplemented handles " + request);
    }

    public void watch(String request) {
        System.out.println("unimplemented watch " + request);
    }
}
