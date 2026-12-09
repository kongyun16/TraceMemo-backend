package com.kongyun.tracememobackend.ai;

import com.kongyun.tracememobackend.ai.tools.ProjectMemoryTools;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.service.AiServices;

import lombok.RequiredArgsConstructor;

import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import java.util.List;

/** 只缓存业务历史，每轮重新绑定工具与模型，避免项目身份和旧工具结果串用。 */
@Component
@RequiredArgsConstructor
public class ProjectMemoryChatServiceFactory {
    private final ApplicationContext applicationContext;

    public ProjectMemoryChatService create(ProjectMemoryTools tools, List<ChatMessage> history) {
        var memory = MessageWindowChatMemory.withMaxMessages(20);
        history.forEach(memory::add);
        StreamingChatModel model =
                applicationContext.getBean("projectMemoryStreamingModel", StreamingChatModel.class);
        return AiServices.builder(ProjectMemoryChatService.class)
                .streamingChatModel(model)
                .chatMemory(memory)
                .tools(tools)
                .maxSequentialToolsInvocations(5)
                .build();
    }
}
