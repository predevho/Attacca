package com.back.support;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.PropertySource;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * 테스트 프로세스마다 Redis 하나를 띄워 끝까지 함께 쓴다. 주소를 처음 물을 때 띄우므로 Redis를 쓰지 않는 테스트만 돌리면 뜨지 않는다.
 */
public class TestRedis implements EnvironmentPostProcessor {

    /** 처음 쓸 때 한 번만 만들어진다. */
    private static final class Holder {
        static final GenericContainer<?> CONTAINER =
                new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);

        static {
            CONTAINER.start();
        }
    }

    /** 스프링 없이 Redis를 쓰는 시험을 위한 연결. */
    public static StringRedisTemplate template() {
        LettuceConnectionFactory factory = new LettuceConnectionFactory(
                Holder.CONTAINER.getHost(), Holder.CONTAINER.getMappedPort(6379));
        factory.afterPropertiesSet();
        factory.start();
        return new StringRedisTemplate(factory);
    }

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        environment.getPropertySources().addFirst(new PropertySource<>("testRedis", this) {
            @Override
            public Object getProperty(String name) {
                return switch (name) {
                    case "spring.data.redis.host" -> Holder.CONTAINER.getHost();
                    case "spring.data.redis.port" -> Holder.CONTAINER.getMappedPort(6379);
                    default -> null;
                };
            }
        });
    }
}
