package com.example.store.order.restClients;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class RestClientConfig {

    @Value("${inventory.service.url}")
    private String baseUrl;

    @Bean
    public RestClient inventoryRestClient(RestClient.Builder builder){
        return builder.baseUrl(baseUrl).build();
    }
}
