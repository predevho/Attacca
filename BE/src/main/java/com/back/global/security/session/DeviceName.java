package com.back.global.security.session;

import java.util.LinkedHashMap;
import java.util.Map;

/** User-Agent에서 "Windows · Chrome"처럼 사람이 알아볼 이름만 뽑는다. 원문은 저장하지 않는다. */
public final class DeviceName {

    private static final String UNKNOWN = "알 수 없는 기기";

    /** 먼저 맞는 것을 쓴다. 아이폰의 UA에는 Mac OS가, 안드로이드의 UA에는 Linux가 함께 들어 있다. */
    private static final Map<String, String> SYSTEMS = ordered(
            "iPhone", "iPhone", "iPad", "iPad", "Android", "Android",
            "Windows", "Windows", "Mac OS X", "Mac", "CrOS", "ChromeOS", "Linux", "Linux");

    /** 대부분의 브라우저가 Chrome이나 Safari라고도 적으므로 구체적인 이름부터 찾는다. */
    private static final Map<String, String> BROWSERS = ordered(
            "KAKAOTALK", "카카오톡", "NAVER(", "네이버", "SamsungBrowser/", "삼성 인터넷", "Whale/", "웨일",
            "Edg", "Edge", "OPR/", "Opera", "Firefox/", "Firefox", "FxiOS/", "Firefox",
            "CriOS/", "Chrome", "Chrome/", "Chrome", "Safari/", "Safari");

    private DeviceName() {
    }

    public static String from(String userAgent) {
        if (userAgent == null) {
            return UNKNOWN;
        }
        String system = find(SYSTEMS, userAgent);
        String browser = find(BROWSERS, userAgent);
        if (system == null || browser == null) {
            return system != null ? system : browser != null ? browser : UNKNOWN;
        }
        return system + " · " + browser;
    }

    private static String find(Map<String, String> names, String userAgent) {
        return names.entrySet().stream().filter(entry -> userAgent.contains(entry.getKey()))
                .map(Map.Entry::getValue).findFirst().orElse(null);
    }

    private static Map<String, String> ordered(String... pairs) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put(pairs[i], pairs[i + 1]);
        }
        return map;
    }
}
