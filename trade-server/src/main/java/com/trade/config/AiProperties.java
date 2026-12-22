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

    /** 模型名称（DeepSeek 现行模型：deepseek-flash / deepseek-v4-pro） */
    private String model = "deepseek-flash";

    /**
     * 思考模式开关，仅对 DeepSeek 系列模型生效：disabled-关闭（客服场景默认，响应更快）、enabled-开启；
     * 留空则不传该字段，便于切换到其他 OpenAI 兼容平台
     */
    private String thinkingMode = "disabled";

    /** 连接超时（秒） */
    private int connectTimeoutSeconds = 2;

    /** 请求超时（秒），需小于前端 10 秒请求超时，保证失败后还有时间走 FAQ 兜底 */
    private int requestTimeoutSeconds = 6;

    /** 携带的历史消息条数（多轮上下文） */
    private int maxHistory = 10;

    /** 历史消息的有效时间窗口（分钟），超过的不带入上下文；<=0 表示不限制 */
    private int historyWindowMinutes = 120;

    /** 单条历史消息带入上下文的最大字数，超出截断，防止上下文过长 */
    private int maxHistoryCharsPerMessage = 300;

    /** 采样温度：客服场景偏低，回答更稳定 */
    private double temperature = 0.3;

    /** 单次回复最大 token 数 */
    private int maxTokens = 300;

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
