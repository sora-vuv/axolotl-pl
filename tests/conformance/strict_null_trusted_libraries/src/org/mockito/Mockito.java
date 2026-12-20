package org.mockito;

public class Mockito extends ArgumentMatchers {

    public static Repository mock(Class<Repository> type) {
        return new Repository();
    }

    public static Repository verify(Repository mock) {
        return mock;
    }

    public static class Repository {

        public String find(String key) {
            return key;
        }
    }
}
