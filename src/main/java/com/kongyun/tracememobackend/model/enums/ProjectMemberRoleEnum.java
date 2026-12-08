package com.kongyun.tracememobackend.model.enums;

import lombok.Getter;

@Getter
public enum ProjectMemberRoleEnum {

    MANAGER("项目经理", "manager"),
    MEMBER("项目成员", "member");

    private final String text;
    private final String value;

    ProjectMemberRoleEnum(String text, String value) {
        this.text = text;
        this.value = value;
    }

    public static ProjectMemberRoleEnum getEnumByValue(String value) {
        for (ProjectMemberRoleEnum role : values()) {
            if (role.value.equals(value)) {
                return role;
            }
        }
        return null;
    }
}
