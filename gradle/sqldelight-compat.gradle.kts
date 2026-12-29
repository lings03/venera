import java.lang.classfile.ClassFile
import java.lang.classfile.ClassTransform
import java.lang.classfile.instruction.InvokeInstruction
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

// Backport https://github.com/sqldelight/sqldelight/pull/6394 to the published plugin only.
// Remove this script and its settings.gradle.kts entry when upgrading from 2.4.1.
abstract class SqlDelightVisibilityFix : TransformAction<TransformParameters.None> {
    @get:InputArtifact
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val inputArtifact: Provider<FileSystemLocation>

    override fun transform(outputs: TransformOutputs) {
        val input = inputArtifact.get().asFile
        if (input.name.removePrefix("instrumented-") != "gradle-plugin-2.4.1.jar") {
            outputs.file(input)
            return
        }
        ZipFile(input).use { source ->
            val database = "app/cash/sqldelight/gradle/SqlDelightDatabase"
            if (source.getEntry("$database.class") == null) {
                outputs.file(input)
                return
            }
            val classFile = ClassFile.of()
            var removed = 0
            val fix =
                ClassTransform.transformingMethodBodies { code, instruction ->
                    if (instruction is InvokeInstruction &&
                        instruction.owner().asInternalName() == "org/gradle/api/artifacts/Configuration" &&
                        instruction.name().equalsString("setVisible") &&
                        instruction.type().equalsString("(Z)Lorg/gradle/api/artifacts/Configuration;")
                    ) {
                        // Drop the boolean and leave the receiver as the fluent setter's result.
                        code.pop()
                        removed++
                    } else {
                        code.with(instruction)
                    }
                }
            // Gradle pairs the original JAR with its instrumented sibling by relative path.
            val path = if (input.name.startsWith("instrumented-")) "instrumented/${input.name}" else input.name
            ZipOutputStream(outputs.file(path).outputStream().buffered()).use { output ->
                for (entry in source.entries()) {
                    output.putNextEntry(ZipEntry(entry.name).apply { time = entry.time })
                    source.getInputStream(entry).use { stream ->
                        if (entry.name.startsWith(database) && entry.name.endsWith(".class")) {
                            output.write(classFile.transformClass(classFile.parse(stream.readBytes()), fix))
                        } else {
                            stream.copyTo(output)
                        }
                    }
                    output.closeEntry()
                }
            }
            check(removed == 5) { "Unexpected SQLDelight plugin, review the visibility fix" }
        }
    }
}

gradle.rootProject {
    val fixed = Attribute.of("com.lings.venera.sqldelight-visibility-fix", String::class.java)
    buildscript.dependencies.artifactTypes.maybeCreate("jar").attributes.attribute(fixed, "original")
    buildscript.dependencies.registerTransform(SqlDelightVisibilityFix::class.java) {
        from.attribute(fixed, "original")
        to.attribute(fixed, "fixed")
    }
    buildscript.configurations.named("classpath") { attributes.attribute(fixed, "fixed") }
}
