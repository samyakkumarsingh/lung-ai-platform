package com.example.lungbackend.auth;

import com.jayway.jsonpath.JsonPath;

public final class JsonTestUtils {

    private JsonTestUtils() {
    }

    public static String readJsonPath(String json, String jsonPath) {
        return JsonPath.read(json, jsonPath);
    }
}
