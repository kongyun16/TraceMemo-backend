package com.kongyun.tracememobackend.ai;

import com.kongyun.tracememobackend.ai.model.ProjectQuestionMatch;

import dev.langchain4j.service.SystemMessage;

public interface ProjectQuestionService {
    @SystemMessage(fromResource = "prompt/project-question.txt")
    ProjectQuestionMatch match(String input);
}
