package com.milesight.beaveriot.integrations.odmshrinetoilet.utils;

import org.springframework.util.ObjectUtils;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class WorkflowExpressionUtils {

    public static final String EXPRESSION_PREFIX = "${";
    public static final String EXPRESSION_SUFFIX = "}";

    private static final Pattern EXPRESSION_PATTERN = Pattern.compile(
            Pattern.quote(EXPRESSION_PREFIX) + "(.+?)" + Pattern.quote(EXPRESSION_SUFFIX)
    );

    public static Object resolveExpression(Object template, Map<String, Object> expressionMap) {
        if (ObjectUtils.isEmpty(template) || ObjectUtils.isEmpty(expressionMap)) {
            return template;
        }

        if (template instanceof Map) {
            Map<String, Object> newMap = new HashMap<>();
            @SuppressWarnings("unchecked")
            Map<String, Object> templateMap = (Map<String, Object>) template;

            templateMap.forEach((oKey, oValue) -> {
                String nk = oKey;
                Object nv = null;
                if (oKey != null) {
                    Object res = replaceSingleString(oKey, expressionMap);
                    if (res instanceof String) {
                        nk = res.toString();
                    }
                }
                if (oValue instanceof String) {
                    Object res = replaceSingleString((String) oValue, expressionMap);
                    nv = res != null ? res : oValue;
                } else if (oValue instanceof Map) {
                    nv = resolveExpression(oValue, expressionMap);
                } else if (oValue instanceof Collection) {
                    nv = resolveExpression(oValue, expressionMap);
                } else {
                    nv = oValue;
                }
                newMap.put(nk, nv);
            });
            return newMap;
        } else if (template instanceof Collection) {
            Collection<?> templateColl = (Collection<?>) template;
            List<Object> resolvedList = new ArrayList<>();
            for (Object item : templateColl) {
                resolvedList.add(resolveExpression(item, expressionMap));
            }
            return resolvedList;
        } else {
            return template;
        }
    }

    public static Object replaceSingleString(String str, Map<String, Object> expressionMap) {
        if (str == null || !str.contains(EXPRESSION_PREFIX)) {
            return str;
        }

        if (str.startsWith(EXPRESSION_PREFIX) && str.endsWith(EXPRESSION_SUFFIX)) {
            String expressionKey = str.substring(EXPRESSION_PREFIX.length(), str.length() - EXPRESSION_SUFFIX.length());
            if (!expressionKey.contains(EXPRESSION_PREFIX) && !expressionKey.contains(EXPRESSION_SUFFIX)) {
                Object replaceValue = expressionMap.get(expressionKey);
                return replaceValue != null ? replaceValue : str;
            }
        }

        Matcher matcher = EXPRESSION_PATTERN.matcher(str);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            String expressionKey = matcher.group(1);
            Object replaceValue = expressionMap.get(expressionKey);
            String valueStr = replaceValue != null ? replaceValue.toString() : matcher.group(0);
            matcher.appendReplacement(sb, Matcher.quoteReplacement(valueStr));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }
}