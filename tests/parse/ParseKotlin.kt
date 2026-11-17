import java.io.File
import org.jetbrains.kotlin.cli.jvm.compiler.KotlinCoreEnvironment
import org.jetbrains.kotlin.cli.jvm.compiler.EnvironmentConfigFiles
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.psi.KtPsiFactory
import org.jetbrains.kotlin.com.intellij.openapi.util.Disposer
import org.jetbrains.kotlin.com.intellij.psi.PsiErrorElement
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil

fun main(args: Array<String>) {
    val disposable = Disposer.newDisposable()
    try {
        val environment = KotlinCoreEnvironment.createForProduction(disposable,
            CompilerConfiguration(), EnvironmentConfigFiles.JVM_CONFIG_FILES)
        val factory = KtPsiFactory(environment.project)
        val errors = File(args[0]).walkTopDown().filter { it.extension == "kt" }.flatMap { source ->
            val file = factory.createFile(source.name, source.readText())
            PsiTreeUtil.collectElementsOfType(file, PsiErrorElement::class.java).asSequence()
                .map { "${source.path}: ${it.errorDescription}" }
        }.toList()
        check(errors.isEmpty()) { errors.joinToString("\n") }
        println("All production Kotlin files parsed successfully")
    } finally { Disposer.dispose(disposable) }
}
