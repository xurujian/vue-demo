package com.trade.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import com.trade.config.AiProperties;
import com.trade.entity.ServiceMessage;
import com.trade.entity.ServiceTicket;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AI 客服多轮记忆与提示词组装测试：用本地 HttpServer 模拟 OpenAI 兼容接口
 */
class AiReplyServiceTest {

    private HttpServer server;
    private final AtomicReference<String> requestBody = new AtomicReference<>();
    private AiReplyService aiReplyService;

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/chat/completions", exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] resp = "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"好的，请稍等\"}}]}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, resp.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(resp);
            }
        });
        server.start();

        AiProperties properties = new AiProperties();
        properties.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
        properties.setApiKey("test-key");
        properties.setModel("test-model");

        aiReplyService = new AiReplyService();
        ReflectionTestUtils.setField(aiReplyService, "aiProperties", properties);
        ReflectionTestUtils.setField(aiReplyService, "objectMapper", new ObjectMapper());
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void 生成请求应携带多轮上下文订单号与会话线索() throws Exception {
        ServiceTicket ticket = new ServiceTicket();
        ticket.setOrderNo("ORD20261222163000123");
        ticket.setNeedHuman(0);

        List<ServiceMessage> history = new ArrayList<>();
        history.add(message("USER", "我的订单 ORD20261222163000123 怎么还没到", 1));
        history.add(message("AI", "这个订单目前是已支付状态，物流暂未接入。", 2));
        history.add(message("SYSTEM", "已为你转接人工客服", 3));
        history.add(message("USER", "那能退款吗", 4));

        String reply = aiReplyService.generateReply("那能退款吗", history, ticket);
        assertEquals("好的，请稍等", reply);

        JsonNode root = new ObjectMapper().readTree(requestBody.get());
        JsonNode messages = root.path("messages");
        // system + user1 + assistant1 + 当前提问
        assertEquals(4, messages.size());
        String systemPrompt = messages.get(0).path("content").asText();
        assertTrue(systemPrompt.contains("ORD20261222163000123"));
        assertTrue(systemPrompt.contains("多轮记忆要求"));
        assertEquals("user", messages.get(1).path("role").asText());
        assertEquals("assistant", messages.get(2).path("role").asText());
        assertEquals("那能退款吗", messages.get(3).path("content").asText());
        assertEquals("那能退款吗", messages.get(3).path("content").asText());
        assertEquals("test-model", root.path("model").asText());
    }

    @Test
    void 当前提问先入库时不重复携带且截断后不出现孤立助手消息() throws Exception {
        List<ServiceMessage> history = new ArrayList<>();
        // 构造超过 max-history=10 的连续消息，首条为 assistant 应被丢弃
        for (int i = 1; i <= 6; i++) {
            history.add(message("USER", "用户问题" + i, i * 2 - 1));
            history.add(message("AI", "回答" + i, i * 2));
        }
        history.add(message("USER", "退款怎么办", 100));

        aiReplyService.generateReply("退款怎么办", history, null);

        JsonNode messages = new ObjectMapper().readTree(requestBody.get()).path("messages");
        // system + 最多 10 条历史 + 当前提问
        assertTrue(messages.size() <= 12);
        assertEquals("user", messages.get(1).path("role").asText());
        assertEquals("user", messages.get(messages.size() - 1).path("role").asText());
        assertEquals("退款怎么办", messages.get(messages.size() - 1).path("content").asText());
        // 相邻同角色消息已合并
        for (int i = 2; i < messages.size(); i++) {
            assertTrue(!messages.get(i).path("role").asText()
                    .equals(messages.get(i - 1).path("role").asText()), "存在相邻同角色消息");
        }
    }

    @Test
    void 超过时间窗口的历史消息不进入上下文() {
        AiProperties properties = (AiProperties) ReflectionTestUtils.getField(aiReplyService, "aiProperties");
        properties.setHistoryWindowMinutes(10);

        List<ServiceMessage> history = new ArrayList<>();
        ServiceMessage old = message("USER", "很久以前的问题", 1);
        old.setCreateTime(LocalDateTime.now().minusMinutes(30));
        history.add(old);
        history.add(message("USER", "现在的问题", 2));

        aiReplyService.generateReply("现在的问题", history, null);
        String body = requestBody.get();
        assertTrue(!body.contains("很久以前的问题"));
        assertTrue(body.contains("现在的问题"));
    }

    @Test
    void FAQ降级支持短追问结合上一轮问题() {
        List<ServiceMessage> history = new ArrayList<>();
        history.add(message("USER", "这个能退款吗", 1));
        history.add(message("AI", "已支付订单可以申请退款。", 2));
        history.add(message("USER", "怎么弄", 3));

        String reply = aiReplyService.faqReply("怎么弄", history);
        assertNotNull(reply);
        assertTrue(reply.contains("订单列表"));
    }

    @Test
    void 转人工意图识别忽略大小写和空格() {
        assertTrue(aiReplyService.isTransferRequest("  请转人工  "));
        assertTrue(aiReplyService.isTransferRequest("我要投诉处理"));
        assertFalse(aiReplyService.isTransferRequest("退款流程怎么操作"));
        assertFalse(aiReplyService.isTransferRequest("   "));
    }

    @Test
    void 寒暄短消息不拼接上一轮问题() {
        List<ServiceMessage> history = new ArrayList<>();
        history.add(message("USER", "这个能退款吗", 1));
        history.add(message("USER", "谢谢", 2));
        assertNull(aiReplyService.faqReply("谢谢", history));
    }

    private ServiceMessage message(String type, String content, int minutesAgo) {
        ServiceMessage message = new ServiceMessage();
        message.setSenderType(type);
        message.setContent(content);
        message.setCreateTime(LocalDateTime.now().minusMinutes(minutesAgo));
        return message;
    }
}
