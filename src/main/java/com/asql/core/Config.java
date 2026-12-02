package com.asql.core;

import com.asql.core.io.HighlightStyle;
import com.asql.core.io.PromptHandler;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;

/**
 * Cache of configuration settings that come from
 * {@link Application}.
 */
public class Config {
    final Collection<String> allowedDrivers;
    final AsqlOpts opts;
    final Map<String, HighlightStyle> name2highlightStyle;
    final PromptHandler promptHandler;

    public Config(Application application) {
        this(application.allowedDrivers(),
                application.getOpts(),
                application.getName2HighlightStyle(),
                application.getPromptHandler());
    }

    public Config(Collection<String> knownDrivers,
                  AsqlOpts opts,
                  Map<String, HighlightStyle> name2HighlightStyle,
                  PromptHandler promptHandler) {
        this.allowedDrivers = knownDrivers == null
                ? null : Collections.unmodifiableSet(new HashSet<>(knownDrivers));
        this.opts = opts;
        this.name2highlightStyle = name2HighlightStyle;
        this.promptHandler = promptHandler;
    }

    public AsqlOpts getOpts() {
        return opts;
    }

    public Map<String, HighlightStyle> getName2HighlightStyle() {
        return name2highlightStyle;
    }

    public PromptHandler getPromptHandler() {
        return promptHandler;
    }

    public Collection<String> getAllowedDrivers() {
        return allowedDrivers;
    }

    public Config withOpts(AsqlOpts opts) {
        return new Config(this.allowedDrivers, opts, this.name2highlightStyle,
                this.promptHandler);
    }

    public Config withPromptHandler(PromptHandler promptHandler) {
        return new Config(this.allowedDrivers, this.opts,
                this.name2highlightStyle,
                promptHandler);
    }
}