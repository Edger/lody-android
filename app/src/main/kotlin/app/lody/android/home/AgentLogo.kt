package app.lody.android.home

import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import app.lody.android.designsystem.LodyIcons

/**
 * Agent provider marks, web `AgentIcon` (iOS `LodyAgentIcon`): builtin and registry agents by
 * their agentType, a terminal for custom commands, and the generic assistant otherwise. The
 * drawables come from the iOS agent SVGs (`scripts/agent-icons.mjs`).
 */
object AgentLogo {
    sealed interface Mark {
        data class Logo(val name: String) : Mark
        data object Terminal : Mark
        data object Generic : Mark
    }

    /** Agent types whose mark has another name (web `AgentIcon`'s special cases). */
    private val aliases = mapOf(
        "antigravity" to "antigravity-acp",
        "claude-p" to "claude",
        "claude-code" to "claude",
        "kimi-code" to "kimi",
        "grok-build" to "grok",
        "pi" to "pi-acp",
    )

    /** Display names matching iOS `LodyAgentIcon.displayNames`. */
    private val displayNames = mapOf(
        "agoragentic-acp" to "Agoragentic",
        "amp-acp" to "Amp",
        "antigravity" to "Antigravity",
        "antigravity-acp" to "Antigravity",
        "auggie" to "Auggie",
        "autohand" to "Autohand",
        "bub" to "Bub",
        "claude" to "Claude Code",
        "claude-code" to "Claude Code",
        "claude-p" to "Claude Code",
        "cline" to "Cline",
        "codebuddy-code" to "CodeBuddy",
        "codex" to "Codex",
        "cortex-code" to "Cortex Code",
        "cursor" to "Cursor",
        "deepagents" to "DeepAgents",
        "deepseek" to "DeepSeek",
        "devin" to "Devin",
        "dimcode" to "Dimcode",
        "factory-droid" to "Factory Droid",
        "fast-agent" to "Fast Agent",
        "gemini" to "Gemini",
        "github-copilot-cli" to "GitHub Copilot",
        "glm" to "GLM",
        "glm-acp-agent" to "GLM",
        "goose" to "Goose",
        "grok" to "Grok",
        "grok-build" to "Grok",
        "junie" to "Junie",
        "kilo" to "Kilo",
        "kimi" to "Kimi Code",
        "kimi-code" to "Kimi Code",
        "mimo" to "MiMo",
        "minimax" to "MiniMax",
        "minimax-code" to "MiniMax",
        "mistral-vibe" to "Mistral Vibe",
        "openai" to "OpenAI",
        "opencode" to "OpenCode",
        "opencode-v2" to "OpenCode",
        "pi" to "Pi",
        "pi-acp" to "Pi",
        "poolside" to "Poolside",
        "qoder" to "Qoder",
        "qwen-code" to "Qwen Code",
        "sorbet" to "Lody Agent",
    )

    fun mark(cliType: String?, agentType: String?): Mark {
        if (cliType == "custom") return Mark.Terminal
        val type = agentType.orEmpty().trim().lowercase()
        val name = aliases[type] ?: type
        return if (name in AgentLogoDrawables) Mark.Logo(name) else Mark.Generic
    }

    /** Display name for an agent, aligned with iOS `LodyAgentIcon.displayName`. */
    fun displayName(cliType: String?, agentType: String?, customLabel: String? = null): String {
        val raw = agentType?.trim().orEmpty()
        if (cliType == "custom" || raw.startsWith("custom-")) {
            return customLabel?.trim()?.takeUnless { it.isEmpty() } ?: "Lody"
        }
        displayNames[raw.lowercase()]?.let { return it }
        if (raw.isNotEmpty()) {
            val joined = raw.split('-', '_')
                .filter { it.isNotEmpty() }
                .joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }
            if (joined.isNotBlank()) return joined
        }
        return "Lody"
    }
}

/** The provider's mark, tinted like an icon. */
@Composable
fun AgentMark(cliType: String?, agentType: String?, tint: Color, modifier: Modifier = Modifier) {
    when (val mark = AgentLogo.mark(cliType, agentType)) {
        is AgentLogo.Mark.Logo -> Icon(painterResource(AgentLogoDrawables.getValue(mark.name)), contentDescription = null, tint = tint, modifier = modifier)
        AgentLogo.Mark.Terminal -> Icon(LodyIcons.Terminal, contentDescription = null, tint = tint, modifier = modifier)
        AgentLogo.Mark.Generic -> Icon(LodyIcons.Agent, contentDescription = null, tint = tint, modifier = modifier)
    }
}
