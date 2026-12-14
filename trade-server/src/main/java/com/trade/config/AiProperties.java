package com.trade.config;

import jakarta.annotation.PostConstruct;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * AI 客服配置：兼容 OpenAI 协议的大模型接口（默认 DeepSeek）
 * 未配置 api-key 时不会发起网络请求，自动降级为本地 FAQ 规则回复
 */
@Slf4j
@Data
@Component
@ConfigurationProperties(prefix = "ai")
public class AiProperties {

    /** 是否启用 AI 自动回复（关闭后只走本地 FAQ） */
    private boolean enabled = true;

    /** 大模型接口地址（OpenAI 兼容），DeepSeek 为 https://api.deepseek.com */
    private String baseUrl = "https://api.deepseek.com";

    /** API Key，建议通过环境变量 AI_API_KEY 注入，不提交到仓库 */
    private String apiKey;

    /** 模型名称 */
    private String model = "deepseek-chat";

    /** 连接超时（秒） */
    private int connectTimeoutSeconds = 2;

    /** 请求超时（秒），需小于前端 10 秒请求超时，保证失败后还有时间走 FAQ 兜底 */
    private int requestTimeoutSeconds = 6;

    /** 携带的历史消息条数（多轮上下文） */
    private int maxHistory = 10;

    /** 配置了 API Key 且启用时才调用大模型 */
    public boolean isConfigured() {
        return enabled && apiKey != null && !apiKey.isBlank();
    }

    @PostConstruct
    public void logStatus() {
        if (isConfigured()) {
            log.info("AI 客服已启用，模型：{}，接口：{}", model, baseUrl);
        } else {
            log.info("未配置 AI API Key（环境变量 AI_API_KEY），客服自动回复使用本地 FAQ 规则");
        }
    }
}
