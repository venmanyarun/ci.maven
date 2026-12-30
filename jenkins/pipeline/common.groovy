// Helpers shared by the pipeline steps: the GitHub commit status, the Artifactory mirror and Maven.
// Loaded by jenkins/buildPipeline.groovy.

// Posts a per-combination commit status. account/repo/credentialsId/sha are intentionally
// omitted so the step infers them from the job's GitHub branch source (the same credentials
// used for the SCM checkout). A notification problem must never fail the build.
def notifyGithub(String context, String status, String description) {
    try {
        githubNotify(
            context: context,
            status: status,
            description: description
        )
    } catch (Throwable e) {
        echo "WARNING: could not post GitHub status '${context}' (${status}): ${e.message}"
    }
}

// Runs the body with the Liberty Tools Artifactory mirror configured for Maven.
// Credentials are exposed as env vars read by the mirror's settings.xml, and the settings
// file path is exposed as LT_ARTIFACTORY_SETTINGS_FILE for use with -s.
def withArtifactory(Closure body) {
    withCredentials([
        string(credentialsId: 'wasdev.artifactory.username', variable: 'LT_ARTIFACTORY_USERNAME'),
        string(credentialsId: 'wasdev.artifactory.password', variable: 'LT_ARTIFACTORY_PASSWORD')
    ]) {
        configFileProvider([
            configFile(fileId: 'liberty.tools.artifactory.settings.xml', variable: 'LT_ARTIFACTORY_SETTINGS_FILE')
        ]) {
            body()
        }
    }
}

// Maven argument that routes a build through the mirror. The nested invoker-plugin ITs
// inherit the outer build's effective settings, so they use the mirror as well.
def artifactoryArgs() {
    return isUnix()
        ? '-s "$LT_ARTIFACTORY_SETTINGS_FILE"'
        : '-s "%LT_ARTIFACTORY_SETTINGS_FILE%"'
}

// Runs a shell command suited to the agent OS.
def exec(String unixCmd, String windowsCmd = null) {
    if (isUnix()) {
        sh unixCmd
    } else {
        bat(windowsCmd ?: unixCmd)
    }
}

// Runs Maven (from the managed Maven tool on PATH) with a shell suited to the agent OS.
def mvn(String args) {
    exec("mvn ${args}")
}

// Runs Maven through the wrapper with a shell suited to the agent OS.
def mvnw(String args) {
    if (isUnix()) {
        sh "./mvnw ${args}"
    } else {
        bat ".\\mvnw.cmd ${args}"
    }
}

// Runs the body within the configured JDK and build environment.
def withBuildEnv(Map options = [:], Closure body) {
    def envVars = [
        "JAVA_HOME=${env.JAVA_HOME}",
        "PATH+JDK=${env.JAVA_BIN}"
    ]
    if (options.mavenHome) {
        envVars << "PATH+MAVEN=${options.mavenHome}/bin".toString()
    }
    if (options.wrapperHome) {
        envVars << "MAVEN_USER_HOME=${options.wrapperHome}".toString()
    }
    if (options.mavenArgs) {
        envVars << "MAVEN_ARGS=${options.mavenArgs}".toString()
    }
    if (options.extraEnv) {
        envVars.addAll(options.extraEnv)
    }
    withEnv(envVars) {
        body()
    }
}

def withBuildEnv(Closure body) {
    withBuildEnv([:], body)
}

return this
