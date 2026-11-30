package com.gifttogether.funding;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.config.TaskManagementConfigUtils;

@TestConfiguration(proxyBeanMethods = false)
class ManualSchedulingTestConfig {
    @Bean
    static BeanFactoryPostProcessor removeScheduledMethodRegistration() {
        return beanFactory -> ((BeanDefinitionRegistry) beanFactory).removeBeanDefinition(
                TaskManagementConfigUtils.SCHEDULED_ANNOTATION_PROCESSOR_BEAN_NAME);
    }
}
