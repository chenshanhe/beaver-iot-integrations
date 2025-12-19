package com.milesight.beaveriot.integrations.odmshrinetoilet.support;

import com.milesight.beaveriot.base.utils.YamlUtils;
import lombok.SneakyThrows;
import org.apache.commons.lang3.StringUtils;
import org.springframework.core.io.ClassPathResource;
import org.springframework.util.StreamUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * @author Luxb
 * @date 2025/12/4 11:06
 **/
public class ResourceLoader {
    private static final Map<Class<?>, Map<String, Object>> resourceCache = new ConcurrentHashMap<>();

    @SneakyThrows
    public static <T> T loadResource(String resourcePath, Class<T> clazz) {
        if (StringUtils.isBlank(resourcePath)) {
            return null;
        }

        Map<String, Object> cache = resourceCache.computeIfAbsent(clazz, k -> new ConcurrentHashMap<>());
        Object resource = cache.computeIfAbsent(resourcePath, k -> {
            try {
                String resourceContent = StreamUtils.copyToString(new ClassPathResource(resourcePath).getInputStream(), StandardCharsets.UTF_8);
                return YamlUtils.fromYAML(resourceContent, clazz);
            } catch (IOException e) {
                throw new RuntimeException("Failed to load resource: " + resourcePath, e);
            }
        });
        return clazz.cast(resource);
    }
}