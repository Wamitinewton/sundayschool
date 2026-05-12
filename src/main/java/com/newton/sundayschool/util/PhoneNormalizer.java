package com.newton.sundayschool.util;

import org.springframework.stereotype.Component;

@Component
public class PhoneNormalizer {

    public String normalise(String raw) {
        if (raw == null) return null;
        String digits = raw.replaceAll("[^\\d]", "");
        if (digits.startsWith("254") && digits.length() == 12) return digits;
        if (digits.startsWith("0") && digits.length() == 10) return "254" + digits.substring(1);
        if (digits.length() == 9) return "254" + digits;
        return digits;
    }
}
