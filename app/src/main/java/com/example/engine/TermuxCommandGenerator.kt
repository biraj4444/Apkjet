package com.example.engine

data class TermuxCommand(
    val id: String,
    val category: String,
    val title: String,
    val command: String
)

object TermuxCommandGenerator {
    fun buildCommands(
        projectSlug: String,
        githubOwner: String,
        githubRepo: String,
        branch: String
    ): List<TermuxCommand> {
        val repoUrl = if (githubOwner.isNotBlank() && githubRepo.isNotBlank()) {
            "https://github.com/$githubOwner/$githubRepo.git"
        } else {
            "https://github.com/<owner>/<repo>.git"
        }
        val activeBranch = branch.ifBlank { "main" }
        val sharedPath = "~/storage/shared/Documents/APKJet/$projectSlug"

        return listOf(
            TermuxCommand(
                "termux_setup", "Termux", "Grant shared storage access",
                "termux-setup-storage && ls -la ~/storage/shared/Documents/APKJet"
            ),
            TermuxCommand(
                "git_clone", "Git", "Clone repository",
                "git clone -b $activeBranch $repoUrl $projectSlug"
            ),
            TermuxCommand(
                "git_status", "Git", "Check status & diff summary",
                "cd $sharedPath && git status -s && git diff --stat"
            ),
            TermuxCommand(
                "git_push", "Git", "Stage, commit & push changes",
                "git add . && git commit -m \"Update from APKJet\" && git push origin $activeBranch"
            ),
            TermuxCommand(
                "py_server", "Python", "Start local preview server",
                "cd $sharedPath && python3 -m http.server 8080"
            ),
            TermuxCommand(
                "node_build", "Node.js", "Install & build web bundle",
                "cd $sharedPath && npm install && npm run build"
            ),
            TermuxCommand(
                "cf_pages", "Cloudflare", "Deploy to Cloudflare Pages",
                "npx wrangler pages deploy dist --project-name=$projectSlug"
            ),
            TermuxCommand(
                "cf_worker", "Cloudflare", "Deploy Cloudflare Worker API",
                "npx wrangler deploy"
            )
        )
    }
}
