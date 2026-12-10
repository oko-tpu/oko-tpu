package ru.tpu.oko.auth.sso;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/** Keeps the existing admin-only deployment working until both TPU credentials are installed. */
public class TpuSsoConfiguredCondition implements Condition {
    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        String id = context.getEnvironment().getProperty("OKO_TPU_CLIENT_ID", "");
        String secret = context.getEnvironment().getProperty("OKO_TPU_CLIENT_SECRET", "");
        return !id.isBlank() && !secret.isBlank();
    }
}
