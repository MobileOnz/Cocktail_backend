package com.application.common.upload;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 업로드 폴더를 /uploads/** 로 서빙한다 (context-path 포함 시 /onz/uploads/**).
 * 운영에서는 nginx 가 /uploads/** 를 디스크에서 직접 서빙하므로 이 경로로 오지 않는다 — 로컬·QA 용.
 */
@Configuration
@RequiredArgsConstructor
public class UploadWebConfig implements WebMvcConfigurer {

    private final ImageStorage storage;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(storage.root().toUri().toString() + "/")
                .setCachePeriod(60 * 60 * 24 * 30);
    }
}
