pipeline {
    
    agent none

    parameters {

        string(
            name: 'CI_COMMON_URL',
            defaultValue: 'https://github.com/OpenLiberty/ci.common.git',
            description: 'ci.common repository URL'
        )

        string(
            name: 'CI_COMMON_BRANCH',
            defaultValue: 'main',
            description: 'ci.common branch to build against'
        )

        string(
            name: 'CI_ANT_URL',
            defaultValue: 'https://github.com/OpenLiberty/ci.ant.git',
            description: 'ci.ant repository URL'
        )

        string(
            name: 'CI_ANT_BRANCH',
            defaultValue: 'main',
            description: 'ci.ant branch to build against'
        )

        booleanParam(
            name: 'RUN_WINDOWS',
            defaultValue: false,
            description: 'Run Windows build and tests'
        )
    }

    options {
        timeout(time: 180, unit: 'MINUTES')
        disableConcurrentBuilds()
    }

    stages {

        stage('PR Verification') {

            matrix {

                axes {

                    axis {
                        name 'JAVA_VERSION'
                        values '8', '11', '25'
                    }

                    axis {
                        name 'RUNTIME'
                        values 'ol', 'wlp'
                    }

                    axis {
                        name 'PLATFORM'
                        values 'linux', 'windows'
                    }
                }

                excludes {

                    exclude {
                        axis {
                            name 'JAVA_VERSION'
                            values '8'
                        }
                        axis {
                            name 'RUNTIME'
                            values 'wlp'
                        }
                    }

                    exclude {
                        axis {
                            name 'JAVA_VERSION'
                            values '11'
                        }
                        axis {
                            name 'RUNTIME'
                            values 'ol'
                        }
                    }
                }

                when {
                    beforeAgent true
                    anyOf {
                        expression { return env.PLATFORM == 'linux' }
                        allOf {
                            expression { return env.PLATFORM == 'windows' }
                            expression { return params.RUN_WINDOWS }
                        }
                    }
                }

                agent {
                    label "${env.PLATFORM == 'windows' ? 'windows' : ''}"
                }

                environment {
                    RUNTIME_VERSION = '26.0.0.6'
                }

                stages {

                    stage('Checkout') {
                        steps {
                            checkout scm
                        }
                    }

                    stage('Checkout ci.common') {
                        steps {
                            dir('ci.common') {
                                git(
                                    url: params.CI_COMMON_URL,
                                    branch: params.CI_COMMON_BRANCH
                                )
                            }
                        }
                    }

                    stage('Checkout ci.ant') {
                        steps {
                            dir('ci.ant') {
                                git(
                                    url: params.CI_ANT_URL,
                                    branch: params.CI_ANT_BRANCH
                                )
                            }
                        }
                    }

                    stage('Configure JDKs and Toolchains') {

                        steps {

                            script {

                                def jdk8Tool = env.PLATFORM == 'linux'
                                    ? 'jdk8'
                                    : 'windows-jdk8'

                                def jdk11Tool = env.PLATFORM == 'linux'
                                    ? 'jdk11'
                                    : 'windows-jdk11'

                                def jdk25Tool = env.PLATFORM == 'linux'
                                    ? 'jdk25'
                                    : 'windows-jdk25'

                                def jdk8Home  = tool(type: 'jdk', name: jdk8Tool)
                                def jdk11Home = tool(type: 'jdk', name: jdk11Tool)
                                def jdk25Home = tool(type: 'jdk', name: jdk25Tool)

                                def jdks = [
                                    '8' : jdk8Home,
                                    '11': jdk11Home,
                                    '25': jdk25Home
                                ]

                                env.JAVA_HOME = jdks[env.JAVA_VERSION]

                                env.JAVA_BIN = isUnix()
                                    ? "${env.JAVA_HOME}/bin"
                                    : "${env.JAVA_HOME}\\bin"

                                def toolchainsXml = """<?xml version="1.0" encoding="UTF-8"?>
<toolchains>

  <toolchain>
    <type>jdk</type>
    <provides>
      <version>8</version>
    </provides>
    <configuration>
      <jdkHome>${jdk8Home}</jdkHome>
    </configuration>
  </toolchain>

  <toolchain>
    <type>jdk</type>
    <provides>
      <version>11</version>
    </provides>
    <configuration>
      <jdkHome>${jdk11Home}</jdkHome>
    </configuration>
  </toolchain>

  <toolchain>
    <type>jdk</type>
    <provides>
      <version>25</version>
    </provides>
    <configuration>
      <jdkHome>${jdk25Home}</jdkHome>
    </configuration>
  </toolchain>

</toolchains>
"""

                                writeFile(
                                    file: 'toolchains.xml',
                                    text: toolchainsXml
                                )

                                if (isUnix()) {

                                    sh '''
                                        mkdir -p $HOME/.m2
                                        cp toolchains.xml $HOME/.m2/toolchains.xml

                                        echo "===== toolchains.xml ====="
                                        cat $HOME/.m2/toolchains.xml
                                    '''

                                } else {

                                    bat '''
                                        if not exist "%USERPROFILE%\\.m2" (
                                            mkdir "%USERPROFILE%\\.m2"
                                        )

                                        copy /Y toolchains.xml "%USERPROFILE%\\.m2\\toolchains.xml"

                                        echo ===== toolchains.xml =====
                                        type "%USERPROFILE%\\.m2\\toolchains.xml"
                                    '''
                                }
                            }
                        }
                    }

                    stage('Install ci.ant') {

                        options {
                            timeout(time: 15, unit: 'MINUTES')
                        }

                        steps {

                            script {

                                withEnv([
                                    "JAVA_HOME=${env.JAVA_HOME}",
                                    "PATH+JDK=${env.JAVA_BIN}"
                                ]) {

                                    if (isUnix()) {

                                        sh '''
                                            java -version
                                            chmod +x mvnw

                                            ./mvnw -V clean install \
                                                -f ci.ant \
                                                --batch-mode \
                                                --no-transfer-progress \
                                                --errors \
                                                -DtrimStackTrace=false \
                                                -DskipTests
                                        '''

                                    } else {

                                        bat '''
                                            java -version

                                            ci.ant\\mvnw.cmd -V clean install ^
                                                --batch-mode ^
                                                --no-transfer-progress ^
                                                --errors ^
                                                -DtrimStackTrace=false ^
                                                -DskipTests
                                        '''
                                    }
                                }
                            }
                        }
                    }

                    stage('Install ci.common') {

                        options {
                            timeout(time: 15, unit: 'MINUTES')
                        }

                        steps {

                            script {

                                withEnv([
                                    "JAVA_HOME=${env.JAVA_HOME}",
                                    "PATH+JDK=${env.JAVA_BIN}"
                                ]) {

                                    if (isUnix()) {

                                        sh '''
                                            ./mvnw -V clean install \
                                                -f ci.common \
                                                --batch-mode \
                                                --no-transfer-progress \
                                                --errors \
                                                -DtrimStackTrace=false \
                                                -DskipTests
                                        '''

                                    } else {

                                        bat '''
                                            ci.common\\mvnw.cmd -V clean install ^
                                                --batch-mode ^
                                                --no-transfer-progress ^
                                                --errors ^
                                                -DtrimStackTrace=false ^
                                                -DskipTests
                                        '''
                                    }
                                }
                            }
                        }
                    }

                    stage('Run tests requiring Java 17+') {

                        when {
                            expression {
                                env.JAVA_VERSION.toInteger() >= 17
                            }
                        }

                        options {
                            timeout(time: 20, unit: 'MINUTES')
                        }

                        steps {

                            script {

                                def cmd =
                                    '-Ponline-its ' +
                                    '-Dinvoker.streamLogsOnFailures=true ' +
                                    '-Dinvoker.test="*setup*,*springboot-3-*,*springboot-4-*,*compile-jsp-source-17-*,*toolchain-java-warning-jvmoption*" ' +
                                    "-Druntime=${env.RUNTIME} " +
                                    "-DruntimeVersion=${env.RUNTIME_VERSION}"

                                withEnv([
                                    "JAVA_HOME=${env.JAVA_HOME}",
                                    "PATH+JDK=${env.JAVA_BIN}"
                                ]) {

                                    if (isUnix()) {
                                        sh "./mvnw -V verify ${cmd}"
                                    } else {
                                        bat ".\\mvnw.cmd -V verify ${cmd}"
                                    }
                                }
                            }
                        }
                    }

                    stage('Run Tests') {

                        options {
                            timeout(time: 90, unit: 'MINUTES')
                        }

                        steps {

                            script {

                                def cmd =
                                    '-Ponline-its ' +
                                    '-Dinvoker.streamLogsOnFailures=true ' +
                                    "-Druntime=${env.RUNTIME} " +
                                    "-DruntimeVersion=${env.RUNTIME_VERSION}"

                                withEnv([
                                    "JAVA_HOME=${env.JAVA_HOME}",
                                    "PATH+JDK=${env.JAVA_BIN}"
                                ]) {

                                    if (isUnix()) {
                                        sh "./mvnw -V verify ${cmd}"
                                    } else {
                                        bat ".\\mvnw.cmd -V verify ${cmd}"
                                    }
                                }
                            }
                        }
                    }
                }

                post {

                    always {

                        script {

                            if (env.PLATFORM == 'linux') {

                                sh """
                                    find . -name 'TEST-*.xml' -path '*/surefire-reports/*' | while read f
                                    do
                                        mv "\$f" "\${f%.xml}-linux-java${env.JAVA_VERSION}.xml"
                                    done || true

                                    find . -name 'TEST-*.xml' -path '*/failsafe-reports/*' | while read f
                                    do
                                        mv "\$f" "\${f%.xml}-linux-java${env.JAVA_VERSION}.xml"
                                    done || true
                                """

                                junit(
                                    allowEmptyResults: true,
                                    checksName: "Linux / Java ${env.JAVA_VERSION}",
                                    testResults: "**/surefire-reports/TEST-*-linux-java${env.JAVA_VERSION}.xml,**/failsafe-reports/TEST-*-linux-java${env.JAVA_VERSION}.xml"
                                )

                            } else {

                                bat """
                                    for /r . %%f in (TEST-*.xml) do (
                                        ren "%%f" "%%~nf-windows-java${env.JAVA_VERSION}.xml"
                                    )
                                """

                                junit(
                                    allowEmptyResults: true,
                                    checksName: "Windows / Java ${env.JAVA_VERSION}",
                                    testResults: "**/surefire-reports/TEST-*-windows-java${env.JAVA_VERSION}.xml,**/failsafe-reports/TEST-*-windows-java${env.JAVA_VERSION}.xml"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
