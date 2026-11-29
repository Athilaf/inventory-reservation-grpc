package com.athilaf.portfolio.inventory.config;

import com.athilaf.portfolio.inventory.domain.InventoryService;
import com.athilaf.portfolio.inventory.grpc.InventoryGrpcService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class InventoryBeans {

    @Bean
    public InventoryService inventoryService() {
        InventoryService service = new InventoryService();
        // Demo seed data — a real deployment would load this from whatever
        // system of record owns inventory counts, not hardcode it.
        service.seed("WIDGET-1", 100);
        return service;
    }

    @Bean
    public InventoryGrpcService inventoryGrpcService(InventoryService inventoryService) {
        return new InventoryGrpcService(inventoryService);
    }
}
