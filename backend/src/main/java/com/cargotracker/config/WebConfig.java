package com.cargotracker.config;

import com.cargotracker.service.storage.FileStorageService;
import com.cargotracker.service.storage.StorageProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Раздача загруженных фотографий как статики: GET /api/files/** -> каталог ./uploads.
 *
 * Почему ресурсный обработчик, а не контроллер: Spring сам ставит Content-Type
 * по расширению, поддерживает Range/If-Modified-Since и, главное, режет любые
 * попытки выйти за пределы каталога («/../» в URL не пройдёт).
 */
@Configuration
@RequiredArgsConstructor
public class WebConfig implements WebMvcConfigurer {

    private static final int CACHE_SECONDS = 3600;

    private final StorageProperties storageProperties;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler(FileStorageService.URL_PREFIX + "**")
                .addResourceLocations(fileLocation())
                .setCachePeriod(CACHE_SECONDS);
    }

    /** Spring ждёт location вида file:/D:/cargo-tracker/uploads/ — обязательно со слэшем на конце. */
    private String fileLocation() {
        String path = storageProperties.root().toUri().getRawPath();
        return "file:" + (path.endsWith("/") ? path : path + "/");
    }
}
