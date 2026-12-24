package com.grapple.esl.product;

import java.util.Map;

public record Product(String store, String code, Map<String, String> data, String updated) {}
