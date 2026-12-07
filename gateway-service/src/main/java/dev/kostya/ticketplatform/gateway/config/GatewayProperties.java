package dev.kostya.ticketplatform.gateway.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "gateway")
public class GatewayProperties {
    private Service service = new Service();
    private Security security = new Security();
    private WaitingRoom waitingRoom = new WaitingRoom();

    @Getter
    @Setter
    public static class Service {
        private String authUri = "http://localhost:8081";
        private String infrastructureUri = "http://localhost:8081";
        private String eventUri = "http://localhost:8081";
        private String orderUri = "http://localhost:8081";
        private String orderWsUri = "ws://localhost:8081";
        private String waitingroomUri = "http://localhost:8081";
    }

    @Getter
    @Setter
    public static class Security {
        private String jwtAccessSecret;
        private String accessCookieName = "access_token";
        private String internalSecret = "dev-internal-secret-change-in-production";
    }

    @Getter
    @Setter
    public static class WaitingRoom {
        private boolean enabled = false;
        private String tokenSecret = "waiting-room-dev-secret-key-change-in-production-32bytes";
    }
}
