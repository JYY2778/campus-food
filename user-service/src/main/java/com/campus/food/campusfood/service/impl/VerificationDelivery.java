package com.campus.food.campusfood.service.impl;

import com.campus.food.campusfood.exception.BizException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class VerificationDelivery {
    private static final Logger log = LoggerFactory.getLogger(VerificationDelivery.class);

    private final RestClient client;
    private final String key;
    private final String emailSender;
    private final String smsSender;

    public VerificationDelivery(@Value("${app.verification.base-url:https://api.brevo.com/v3}") String base,
            @Value("${BREVO_API_KEY:}") String key,
            @Value("${BREVO_EMAIL_SENDER:}") String emailSender,
            @Value("${BREVO_SMS_SENDER:}") String smsSender) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(6));
        this.client = RestClient.builder().requestFactory(factory).baseUrl(base).build();
        this.key = key;
        this.emailSender = emailSender;
        this.smsSender = smsSender;
    }

    public void send(String type, String target, String code) {
        boolean sms = "PHONE".equals(type);
        if (key.isBlank()) {
            log.warn("未配置 BREVO_API_KEY，验证码仅写入日志：type={}，target={}，code={}", type, target, code);
            return;
        }
        if ((sms ? smsSender : emailSender).isBlank()) {
            throw new BizException(sms ? "短信发送渠道尚未配置" : "邮件发送渠道尚未配置");
        }
        String content = "校园食光验证码 " + code + "，5 分钟内有效。";
        Map<String, ?> body = sms
                ? Map.of("sender", smsSender, "recipient", "86" + target, "content", content, "unicodeEnabled", true)
                : Map.of("sender", Map.of("email", emailSender), "to", List.of(Map.of("email", target)),
                         "subject", "校园食光验证码", "textContent", content);
        try {
            client.post().uri(sms ? "/transactionalSMS/send" : "/smtp/email")
                    .header("api-key", key).contentType(MediaType.APPLICATION_JSON)
                    .body(body).retrieve().toBodilessEntity();
        } catch (RestClientException e) {
            throw new BizException("验证码发送失败，请稍后重试");
        }
    }
}
