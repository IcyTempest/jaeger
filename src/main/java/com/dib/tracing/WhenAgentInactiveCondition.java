package com.dib.tracing;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

class WhenAgentInactiveCondition implements Condition {

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        String agentActive = context.getEnvironment().getProperty("oteljaeger.agent.active", "false");
        return !"true".equals(agentActive);
    }
}
