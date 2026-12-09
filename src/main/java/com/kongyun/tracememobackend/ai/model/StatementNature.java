package com.kongyun.tracememobackend.ai.model;

/** 原文陈述性质，供人工审核时核对。 */
public enum StatementNature {
    /** 明确陈述的现状、责任、决定或约束。 */
    ASSERTION,
    /** 计划、目标或预计安排。 */
    PLAN,
    /** 尚未确认采纳的建议或提议。 */
    PROPOSAL,
    /** 原文明示仍待确定的事项。 */
    UNDETERMINED
}
