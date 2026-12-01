package com.incidentcopilot.order.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class PaymentClientConfig {

    /**
     * 订单服务调用支付服务的客户端。readTimeout 故意设置为 800ms：
     * 支付服务一旦变慢，这里会稳定地产生 "Read timed out"，成为 Agent 的证据。
     */
    @Bean
    public RestClient paymentRestClient(@Value("${app.payment-base-url}") String baseUrl) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(500);
        factory.setReadTimeout(800);
        return RestClient.builder()
                .requestFactory(factory)
                .baseUrl(baseUrl)
                .build();
    }
}
