package com.kongyun.tracememobackend.model.req.investigation;

import lombok.Data;

import java.util.List;

/** 调查分析与原始事实分开存放，引用由服务端核验。 */
@Data
public class InvestigationReportContent {
    private String title;
    private String summary;
    private List<Finding> conclusions;
    private List<Finding> conflicts;
    private List<String> gaps;
    private List<String> suggestions;

    @Data
    public static class Finding {
        private String text;
        private List<Long> paragraphIds;
    }
}
