package io.github.slowq.core;

/**
 * 归一化配置：控制词法引擎对少数语义敏感片段的处理。
 *
 * <p>{@link #parameterizeLimit} 控制 {@code LIMIT/OFFSET} 后的数字是否折叠为 {@code ?}；
 * {@link #collapseInLists} 控制 {@code IN (1,2,3)} 是否折叠为 {@code IN (?)}。</p>
 */
public final class NormalizerConfig {

    private final boolean parameterizeLimit;
    private final boolean collapseInLists;

    private NormalizerConfig(boolean parameterizeLimit, boolean collapseInLists) {
        this.parameterizeLimit = parameterizeLimit;
        this.collapseInLists = collapseInLists;
    }

    public static NormalizerConfig defaults() {
        return new NormalizerConfig(true, true);
    }

    public static Builder builder() {
        return new Builder();
    }

    public boolean parameterizeLimit() {
        return parameterizeLimit;
    }

    public boolean collapseInLists() {
        return collapseInLists;
    }

    public static final class Builder {
        private boolean parameterizeLimit = true;
        private boolean collapseInLists = true;

        public Builder parameterizeLimit(boolean parameterizeLimit) {
            this.parameterizeLimit = parameterizeLimit;
            return this;
        }

        public Builder collapseInLists(boolean collapseInLists) {
            this.collapseInLists = collapseInLists;
            return this;
        }

        public NormalizerConfig build() {
            return new NormalizerConfig(parameterizeLimit, collapseInLists);
        }
    }
}