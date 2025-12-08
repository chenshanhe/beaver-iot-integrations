package com.milesight.beaveriot.integrations.odmshrinetoilet.support;

import com.milesight.beaveriot.base.utils.YamlUtils;
import lombok.SneakyThrows;
import org.apache.commons.lang3.StringUtils;
import org.springframework.core.io.ClassPathResource;
import org.springframework.util.StreamUtils;

import java.nio.charset.StandardCharsets;

/**
 * @author Luxb
 * @date 2025/12/4 11:06
 **/
public class ResourceLoader {
    @SneakyThrows
    public static <T> T loadResource(String resourcePath, Class<T> clazz) {
        if (StringUtils.isEmpty(resourcePath)) {
            return null;
        }

        String resourceContent = StreamUtils.copyToString(new ClassPathResource(resourcePath).getInputStream(), StandardCharsets.UTF_8);
        return YamlUtils.fromYAML(resourceContent, clazz);
    }
}