package com.slotmind;

import com.slotmind.support.SynchronousTaskExecutorTestConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * P-01 red test: the skeleton must boot with no LLM key and no network (AC-FND-01).
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(SynchronousTaskExecutorTestConfig.class)
@DisplayName("AC-FND-01 the application context boots with no LLM key and no network")
class SlotMindApplicationTests {

    @Test
    void contextLoads() {
    }
}
