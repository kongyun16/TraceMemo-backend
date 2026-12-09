package com.kongyun.tracememobackend.ai;

import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** 验证模型只选择输入目录中的事项，不生成事实值。 */
@SpringBootTest
class ProjectQuestionServiceTest {
    @Resource
    private ProjectQuestionService projectQuestionService;

    @Test
    void locatesDeliveryDate() {
        var result = projectQuestionService.match("""
                {"question":"FreeCoding的部署功能什么时候交付？","history":"[]","catalog":[
                 {"id":21,"subject":"FreeCoding部署功能","attribute":"交付日期","factType":"DELIVERY_DATE"},
                 {"id":22,"subject":"FreeCoding应用预览页面","attribute":"负责人","factType":"RESPONSIBLE_PERSON"}
                ]}
                """);
        assertNotNull(result);
        assertEquals(List.of(21L), result.getFactIds());
        assertFalse(result.isAmbiguous());
    }
}
