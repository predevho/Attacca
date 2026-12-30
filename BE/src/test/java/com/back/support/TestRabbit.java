package com.back.support;

import static org.assertj.core.api.Assertions.assertThat;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.PropertySource;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/** 테스트 프로세스마다 RabbitMQ 하나를 띄워 함께 쓴다. 주소를 처음 물을 때 띄우므로 채팅 설정을 쓰지 않는 테스트만 돌리면 뜨지 않는다. */
public class TestRabbit implements EnvironmentPostProcessor {

    private static final int STOMP = 61613;

    private static final class Holder {
        static final GenericContainer<?> CONTAINER =
                new GenericContainer<>(DockerImageName.parse("rabbitmq:4.4-alpine"))
                        .withCopyFileToContainer(MountableFile.forHostPath("../deploy/rabbitmq/enabled_plugins"),
                                "/etc/rabbitmq/enabled_plugins")
                        .withExposedPorts(STOMP)
                        .waitingFor(Wait.forLogMessage(".*Server startup complete.*", 1));

        static {
            CONTAINER.start();
        }
    }

    /** RabbitMQ 안에서 관리 명령을 실행하고 출력을 돌려준다. */
    public static String ctl(String... arguments) throws Exception {
        String[] command = new String[arguments.length + 2];
        command[0] = "rabbitmqctl";
        command[1] = "-q";
        System.arraycopy(arguments, 0, command, 2, arguments.length);
        ExecResult result = Holder.CONTAINER.execInContainer(command);
        assertThat(result.getExitCode()).as(result.getStderr()).isZero();
        return result.getStdout();
    }

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        environment.getPropertySources().addFirst(new PropertySource<>("testRabbit", this) {
            @Override
            public Object getProperty(String name) {
                return switch (name) {
                    case "app.chat-broker.host" -> Holder.CONTAINER.getHost();
                    case "app.chat-broker.port" -> Holder.CONTAINER.getMappedPort(STOMP);
                    default -> null;
                };
            }
        });
    }
}
