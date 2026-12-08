package com.kongyun.tracememobackend.model.enums;

import com.fasterxml.jackson.annotation.JsonValue;

public enum ProjectStatusEnum {
    ACTIVE("active"),
    ARCHIVED("archived");

    private final String value;

    ProjectStatusEnum(String value) {
        this.value = value;
    }

    @JsonValue
    public String getValue() {
        return value;
    }

    public static ProjectStatusEnum fromValue(String value) {
        for (ProjectStatusEnum status : values()) {
            if (status.value.equals(value)) {
                return status;
            }
        }
        throw new IllegalArgumentException("未知项目状态：" + value);
    }
}
