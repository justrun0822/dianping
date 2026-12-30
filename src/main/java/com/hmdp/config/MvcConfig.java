package com.hmdp.config;

import com.hmdp.interceptor.UvStatisticsInterceptor;
import com.hmdp.service.UvStatisticsService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Files;
import java.nio.file.Path;

@Configuration
public class MvcConfig implements WebMvcConfigurer {
    private final UvStatisticsService uvStatisticsService;
    private final String uploadDirectory;

    public MvcConfig(
            UvStatisticsService uvStatisticsService,
            @Value("${hmdp.upload.directory:./uploads}") String uploadDirectory) {
        this.uvStatisticsService = uvStatisticsService;
        this.uploadDirectory = uploadDirectory;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new UvStatisticsInterceptor(uvStatisticsService))
                .addPathPatterns("/**").order(1);
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        Path uploadRoot = Path.of(uploadDirectory).toAbsolutePath().normalize();
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(uploadRoot.toUri().toString());

        Path localImgs = Path.of("./hmdp-frontend-html/imgs").toAbsolutePath().normalize();
        if (Files.isDirectory(localImgs)) {
            registry.addResourceHandler("/imgs/**")
                    .addResourceLocations(localImgs.toUri().toString());
        }
    }
}
