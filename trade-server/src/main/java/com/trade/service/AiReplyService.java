package com.trade.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.trade.config.AiProperties;
import com.trade.entity.ServiceMessage;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * AI 客服自动回复：优先调用大模型（OpenAI 兼容协议），未配置或失败时降级为本地 FAQ 规则
 */
@Slf4j
@Service
public class AiReplyService {

    private static final String SYSTEM_PROMPT = """
            你是 xvexi 电商后台系统的在线客服助手。请用简体中文、友好简洁地回答（不超过150字）。
            系统功能：
            - 商品：商品列表查看、商品上下架（后台）、下单页勾选商品并填写数量下单；
            - 订单：订单列表查看状态，待支付订单需在 20 分钟内完成支付，超时自动取消；
            - 支付：支持支付宝沙箱支付，点击「去支付」打开收银台；
            - 售后：已支付订单可申请退款或退货退款，提交后库存自动恢复；
            - 地址：在「收货地址」菜单维护本人地址，下单时选择；
            - 账号：在「用户管理」修改密码，修改后需要重新登录。
            不要编造订单状态、物流或价格信息；无法确定时，请用户提供订单号或回复「转人工」。
            """;

    /** 本地 FAQ：关键词（| 分隔）→ 回复；按注册顺序匹配 */
    private static final Map<String, String> FAQ_RULES = new LinkedHashMap<>();

    static {
        FAQ_RULES.put("退款|退货|售后|退钱",
                "已支付的订单可在「订单列表」点击「退款」或「退货」，填写原因提交即可，库存会自动恢复，处理结果可在订单状态中查看。");
        FAQ_RULES.put("支付|付款|支付宝|收银台",
                "支持支付宝沙箱支付：在「订单列表」点击「去支付」会打开收银台；待支付订单超过 20 分钟会自动超时取消。");
        FAQ_RULES.put("地址|收货人|收货信息",
                "可在「收货地址」菜单新增或修改地址并设为默认，下单时会自动选中；订单会保存下单时的收货信息快照。");
        FAQ_RULES.put("物流|发货|快递|配送",
                "当前为演示系统，暂未接入真实物流，订单状态可在「订单列表」查看。");
        FAQ_RULES.put("密码|登录|账号|账户",
                "登录后可在「用户管理」修改密码，修改成功后当前登录会失效，需要重新登录。");
        FAQ_RULES.put("下单|购买|订单",
                "在「订单下单」页勾选商品、填写数量并选择收货地址即可下单；下单后到「订单列表」完成支付。");
        FAQ_RULES.put("库存|商品|上架|下架",
                "商品库存会实时校验，库存不足时会提示「库存数量不足」，请调整数量后重试；商品上下架在「商品管理」菜单操作。");
        FAQ_RULES.put("发票|优惠|优惠券|改价",
                "当前系统暂不支持发票、优惠券与改价功能。");
    }

    private static final String[] TRANSFER_KEYWORDS = {"人工", "真人", "转接", "投诉"};

    @Resource
    private AiProperties aiProperties;

    @Resource
    private ObjectMapper objectMapper;

    /**
     * 调用大模型生成回复；未配置、超时或异常时返回 null，由 FAQ 兜底
     *
     * @param question 用户最新提问
     * @param history  最近会话消息（含当前提问），用于多轮上下文
     */
    public String generateReply(String question, List<ServiceMessage> history) {
        if (!aiProperties.isConfigured()) {
            return null;
        }
        try {
            List<Map<String, String>> messages = new ArrayList<>();
            messages.add(Map.of("role", "system", "content", SYSTEM_PROMPT));

            int from = Math.max(0, history.size() - aiProperties.getMaxHistory());
            for (ServiceMessage message : history.subList(from, history.size())) {
                if (ServiceMessage.TYPE_SYSTEM.equals(message.getSenderType())) {
                    continue;
                }
                String role = ServiceMessage.TYPE_USER.equals(message.getSenderType()) ? "user" : "assistant";
                messages.add(Map.of("role", role, "content", message.getContent()));
            }
            if (messages.size() == 1) {
                messages.add(Map.of("role", "user", "content", question));
            }

            Map<String, Object> body = new HashMap<>();
            body.put("model", aiProperties.getModel());
            body.put("messages", messages);
            body.put("temperature", 0.3);
            body.put("max_tokens", 300);

            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(Math.max(1, aiProperties.getConnectTimeoutSeconds())))
                    .build();
            HttpRequest request = HttpRequest.newBuilder(URI.create(trimSlash(aiProperties.getBaseUrl()) + "/chat/completions"))
                    .timeout(Duration.ofSeconds(Math.max(2, aiProperties.getRequestTimeoutSeconds())))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + aiProperties.getApiKey())
                    .POST(HttpRequest.BodyPublishers.ofString(
                            objectMapper.writeValueAsString(body), StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                log.warn("AI 客服接口返回 {}，降级本地 FAQ：{}", response.statusCode(), abbreviate(response.body()));
                return null;
            }
            JsonNode content = objectMapper.readTree(response.body())
                    .path("choices").path(0).path("message").path("content");
            String reply = content.asText("").trim();
            return reply.isEmpty() ? null : reply;
        } catch (Exception e) {
            log.warn("AI 客服调用失败，降级本地 FAQ：{}", e.getMessage());
            return null;
        }
    }

    /**
     * 本地 FAQ 规则匹配，未命中返回 null（由调用方转人工）
     */
    public String faqReply(String question) {
        if (question == null || question.isBlank()) {
            return null;
        }
        String text = question.toLowerCase(Locale.ROOT);
        for (Map.Entry<String, String> entry : FAQ_RULES.entrySet()) {
            for (String keyword : entry.getKey().split("\\|")) {
                if (text.contains(keyword)) {
                    return entry.getValue();
                }
            }
        }
        return null;
    }

    /** 用户是否明确要求转人工 */
    public boolean isTransferRequest(String question) {
        if (question == null) {
            return false;
        }
        for (String keyword : TRANSFER_KEYWORDS) {
            if (question.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private String trimSlash(String url) {
        if (url == null || url.isBlank()) {
            return "https://api.deepseek.com";
        }
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private String abbreviate(String text) {
        if (text == null) {
            return "";
        }
        return text.length() > 200 ? text.substring(0, 200) + "..." : text;
    }
}
