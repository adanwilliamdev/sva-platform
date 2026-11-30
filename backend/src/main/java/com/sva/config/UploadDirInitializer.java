package com.sva.config;

import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.nio.file.Files;
import org.springframework.stereotype.Component;

/** Garante que o diretório de uploads exista ao iniciar. */
@Component
public class UploadDirInitializer {

    private final SvaProperties props;

    public UploadDirInitializer(SvaProperties props) {
        this.props = props;
    }

    @PostConstruct
    void init() throws IOException {
        Files.createDirectories(props.uploadDir());
    }
}
