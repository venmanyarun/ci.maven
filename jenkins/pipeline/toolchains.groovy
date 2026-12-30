// Selects the JDK of the combination and writes the Maven toolchains file.
// Loaded by jenkins/buildPipeline.groovy.

// Sets env.JAVA_HOME and env.JAVA_BIN to the JDK of config.javaVersion and installs ~/.m2/toolchains.xml.
def configure(Map config, List supportedJdks = ['8', '11', '25']) {

    def prefix =
        config.platform == 'windows'
            ? 'windows-jdk'
            : 'jdk'

    def jdks = [:]
    for (ver in supportedJdks) {
        jdks[ver.toString()] = tool(type: 'jdk', name: "${prefix}${ver}")
    }

    env.JAVA_HOME =
        jdks[config.javaVersion.toString()]

    env.JAVA_BIN =
        isUnix()
            ? "${env.JAVA_HOME}/bin"
            : "${env.JAVA_HOME}\\bin"

    def entries = jdks.collect { ver, home ->
        """  <toolchain>
    <type>jdk</type>
    <provides><version>${ver}</version></provides>
    <configuration>
      <jdkHome>${home}</jdkHome>
    </configuration>
  </toolchain>"""
    }.join('\n\n')

    def toolchainsXml = """<?xml version="1.0" encoding="UTF-8"?>
<toolchains>

${entries}

</toolchains>
"""

    def m2Dir = isUnix() ? "${env.HOME}/.m2" : "${env.USERPROFILE}\\.m2"
    writeFile(file: "${m2Dir}/toolchains.xml", text: toolchainsXml)
}

return this
