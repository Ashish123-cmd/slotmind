package com.slotmind.domain.model;

import com.slotmind.domain.exception.IllegalStateTransition;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * AC-DOM-01…05: one immutable, reusable transition table, declared once per aggregate.
 *
 * <p>Why a table instead of {@code if} chains inside the entity: the allowed moves then exist in exactly
 * one place, can be enumerated (so a test can prove the list is <em>exactly</em> right, not just that a
 * few happy paths work), and are impossible to mutate at runtime. The machine holds no {@code current}
 * state — callers pass the state in and get the new state back — which is what keeps it a pure,
 * stateless unit testable without Spring.
 *
 * <p>Determinism matters here (AC-ENG-07): patterns use {@link LinkedHashMap}/{@link LinkedHashSet}, so
 * iteration order follows declaration order rather than hash order.
 */
public final class StateMachine<S extends Enum<S>> {

    private final String name;
    private final Map<S, Set<S>> allowed;

    private StateMachine(String name, Map<S, Set<S>> allowed) {
        this.name = name;
        this.allowed = allowed;
    }

    /** Starts a table for the aggregate called {@code name}, e.g. {@code "Appointment"}. */
    public static <S extends Enum<S>> Builder<S> named(String name) {
        return new Builder<>(name);
    }

    public String name() {
        return name;
    }

    public boolean canTransition(S from, S to) {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        return allowedFrom(from).contains(to);
    }

    /** The legal destinations from {@code from}; empty when the state is terminal. */
    public Set<S> allowedFrom(S from) {
        Objects.requireNonNull(from, "from");
        return allowed.getOrDefault(from, Set.of());
    }

    /**
     * Returns {@code to} when the move is legal, otherwise throws {@link IllegalStateTransition}
     * (AC-DOM-05). Callers assign the result, so a rejected move cannot change the aggregate.
     */
    public S transition(S from, S to) {
        if (!canTransition(from, to)) {
            throw new IllegalStateTransition(name, from, to);
        }
        return to;
    }

    /** Declares transitions fluently; {@link #build()} freezes the table. */
    public static final class Builder<S extends Enum<S>> {

        private final String name;
        private final Map<S, Set<S>> allowed = new LinkedHashMap<>();

        private Builder(String name) {
            this.name = Objects.requireNonNull(name, "name");
        }

        /** Adds every destination declared for {@code from}; call it once per source state. */
        @SafeVarargs
        public final Builder<S> allow(S from, S first, S... rest) {
            Set<S> targets = allowed.computeIfAbsent(Objects.requireNonNull(from, "from"),
                    key -> new LinkedHashSet<>());
            targets.add(Objects.requireNonNull(first, "to"));
            for (S target : rest) {
                targets.add(Objects.requireNonNull(target, "to"));
            }
            return this;
        }

        public StateMachine<S> build() {
            Map<S, Set<S>> frozen = new LinkedHashMap<>();
            allowed.forEach((from, targets) ->
                    frozen.put(from, Collections.unmodifiableSet(new LinkedHashSet<>(targets))));
            return new StateMachine<>(name, Collections.unmodifiableMap(frozen));
        }
    }
}
