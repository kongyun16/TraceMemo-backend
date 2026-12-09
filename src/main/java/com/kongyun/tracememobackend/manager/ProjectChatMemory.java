package com.kongyun.tracememobackend.manager;

import com.kongyun.tracememobackend.mapper.ProjectChatMapper;
import com.kongyun.tracememobackend.model.enums.ChatMessageRoleEnum;

import dev.langchain4j.data.message.*;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.*;

/** 沿用FreeCoding的20条滑动窗口，MySQL为历史真源，Redis仅作可失效缓存。 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ProjectChatMemory {
    private final StringRedisTemplate stringRedisTemplate;
    private final ProjectChatMapper projectChatMapper;

    public List<ChatMessage> history(String sessionId) {
        var rows = new ArrayList<>(projectChatMapper.history(sessionId));
        Collections.reverse(rows);
        var memory = MessageWindowChatMemory.withMaxMessages(20);
        int length = 0;
        // 从最近消息起控制文本预算，避免长回答占满模型输入。
        List<ChatMessage> selected = new ArrayList<>();
        for (int index = rows.size() - 1; index >= 0; index--) {
            var row = rows.get(index);
            if (length + row.getContent().length() > 12000) break;
            length += row.getContent().length();
            selected.add(
                    row.getRole() == ChatMessageRoleEnum.USER
                            ? UserMessage.from(row.getContent())
                            : AiMessage.from(row.getContent()));
        }
        Collections.reverse(selected);
        if (!selected.isEmpty() && selected.getFirst() instanceof AiMessage) {
            selected.removeFirst();
        }
        selected.forEach(memory::add);
        String canonical = ChatMessageSerializer.messagesToJson(memory.messages());
        String key = "tracememo:chat:window:" + sessionId;
        try {
            String cached = stringRedisTemplate.opsForValue().get(key);
            // 只复用与数据库一致的缓存，停止或失败的消息不会进入窗口。
            if (canonical.equals(cached)) return ChatMessageDeserializer.messagesFromJson(cached);
            stringRedisTemplate.opsForValue().set(key, canonical, Duration.ofDays(7));
        } catch (RuntimeException exception) {
            log.warn("Redis聊天窗口不可用，使用数据库恢复上下文，会话：{}", sessionId);
        }
        return memory.messages();
    }
}
