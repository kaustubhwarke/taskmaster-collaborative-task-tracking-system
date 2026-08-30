package com.taskmaster.common.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class BaseEntityTest {

    private static class ConcreteEntityA extends BaseEntity {
    }

    private static class ConcreteEntityB extends BaseEntity {
    }

    @Test
    void equals_sameIdSameClass_areEqual() {
        UUID id = UUID.randomUUID();
        ConcreteEntityA a = new ConcreteEntityA();
        a.setId(id);
        ConcreteEntityA b = new ConcreteEntityA();
        b.setId(id);

        assertThat(a).isEqualTo(b);
        assertThat(a.hashCode()).isEqualTo(b.hashCode());
    }

    @Test
    void equals_differentId_areNotEqual() {
        ConcreteEntityA a = new ConcreteEntityA();
        a.setId(UUID.randomUUID());
        ConcreteEntityA b = new ConcreteEntityA();
        b.setId(UUID.randomUUID());

        assertThat(a).isNotEqualTo(b);
    }

    @Test
    void equals_twoDifferentTransientEntitiesWithNullId_areNotEqual() {
        ConcreteEntityA a = new ConcreteEntityA();
        ConcreteEntityA b = new ConcreteEntityA();

        assertThat(a).isNotEqualTo(b);
    }

    @Test
    void equals_sameTransientInstance_isReflexivelyEqual() {
        ConcreteEntityA a = new ConcreteEntityA();

        assertThat(a).isEqualTo(a);
    }

    @Test
    void equals_sameInstance_isEqual() {
        ConcreteEntityA a = new ConcreteEntityA();
        a.setId(UUID.randomUUID());

        assertThat(a).isEqualTo(a);
    }

    @Test
    void equals_differentClassSameId_isNotEqual() {
        UUID id = UUID.randomUUID();
        ConcreteEntityA a = new ConcreteEntityA();
        a.setId(id);
        ConcreteEntityB b = new ConcreteEntityB();
        b.setId(id);

        assertThat(a).isNotEqualTo(b);
    }

    @Test
    void equals_null_isNotEqual() {
        ConcreteEntityA a = new ConcreteEntityA();
        a.setId(UUID.randomUUID());

        assertThat(a).isNotEqualTo(null);
    }

    @Test
    void equals_unrelatedType_isNotEqual() {
        ConcreteEntityA a = new ConcreteEntityA();
        a.setId(UUID.randomUUID());

        assertThat(a).isNotEqualTo("not an entity");
    }
}
