package com.wisteso.wirc.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class LauncherTest {

    private String original;

    @BeforeEach
    void saveVersion() {
        original = System.getProperty("java.specification.version");
    }

    @AfterEach
    void restoreVersion() {
        System.setProperty("java.specification.version", original);
    }

    @ParameterizedTest
    @CsvSource({"1.8, 8", "11, 11", "21, 21", "25, 25", "26.0, 26", "garbage, 0"})
    void parsesSpecificationVersion(String spec, int expected) {
        System.setProperty("java.specification.version", spec);
        assertEquals(expected, Launcher.javaFeatureVersion());
    }
}
