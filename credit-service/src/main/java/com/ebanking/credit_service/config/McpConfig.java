package com.ebanking.credit_service.config;

import com.ebanking.credit_service.mcp.CreditMcpTools;

import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class McpConfig {

    // The MCP server starter publishes every ToolCallback bean it finds.
    @Bean
    ToolCallbackProvider creditTools(CreditMcpTools tools) {
        return ToolCallbackProvider.from(ToolCallbacks.from(tools));
    }
}
