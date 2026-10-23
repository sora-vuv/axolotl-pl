package org.springframework.boot.test.web.client;

import org.springframework.http.ResponseEntity;

public class TestRestTemplate {

    public <T> ResponseEntity<T> getForEntity(String url, Class<T> responseType, Object... urlVariables) {
        return new ResponseEntity<>();
    }

    public <T> ResponseEntity<T> postForEntity(String url, Object request, Class<T> responseType, Object... urlVariables) {
        return new ResponseEntity<>();
    }

    public <T> T getForObject(String url, Class<T> responseType, Object... urlVariables) {
        return null;
    }
}
