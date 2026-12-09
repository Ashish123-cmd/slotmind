package com.slotmind;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * SlotMind — AI re-scheduling engine.
 *
 * <p>Layer map (see docs/IMPLEMENTATION_PLAN.md):
 * {@code web -> service -> scheduling (pure) -> repository}, with {@code event}/{@code agent}
 * decoupling the status-change endpoints from the re-scheduling loop.
 */
@SpringBootApplication
public class SlotMindApplication {

    public static void main(String[] args) {
        SpringApplication.run(SlotMindApplication.class, args);
    }
}
