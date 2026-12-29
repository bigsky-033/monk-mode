// Adds the task `:app:appLibraries`. It prints every library that ends up in the released app, also
// those that other libraries bring along, as `group:name@version`.
//   ./gradlew -q --init-script ../.github/scripts/app-libraries.init.gradle.kts :app:appLibraries
allprojects {
    if (path != ":app") return@allprojects
    tasks.register("appLibraries") {
        val root = configurations.named("releaseRuntimeClasspath").flatMap { it.incoming.resolutionResult.rootComponent }
        doLast {
            val found = mutableSetOf<ResolvedComponentResult>()
            fun visit(component: ResolvedComponentResult) {
                if (!found.add(component)) return
                component.dependencies.forEach { dependency ->
                    check(dependency is ResolvedDependencyResult) { "Cannot find $dependency" }
                    visit(dependency.selected)
                }
            }
            visit(root.get())
            found
                .mapNotNull { it.id as? ModuleComponentIdentifier }
                .forEach { println("${it.group}:${it.module}@${it.version}") }
        }
    }
}
