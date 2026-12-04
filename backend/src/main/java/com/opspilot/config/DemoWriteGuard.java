package com.opspilot.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class DemoWriteGuard {

    private final boolean readOnly;

    public DemoWriteGuard(@Value("${opspilot.demo.read-only:false}") boolean readOnly) {
        this.readOnly = readOnly;
    }

    public void checkWritable() {
        if (readOnly) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Demo environment is read-only"
            );
        }
    }
}
