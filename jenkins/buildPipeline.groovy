def run(Map config) {

    pipeline {

        agent {
            label config.platform == 'windows' ? 'windows' : ''
        }

        options {
            timeout(
                time: config.platform == 'windows' ? 170 : 130,
                unit: 'MINUTES'
            )
            disableConcurrentBuilds()
        }

        environment {

            PLATFORM = "${config.platform}"
            JAVA_VERSION = "${config.javaVersion}"
            RUNTIME = "${config.runtime}"

            CELL_NAME =
                "${config.platform.toUpperCase()} | Java ${config.javaVersion} | ${config.runtime}"
        }

        stages {

            stage('Checkout Project') {

                steps {
                    checkout scm
                }
            }

            stage('Initialize') {

                steps {

                    script {

                        def cfg = readYaml(
                            file: 'jenkins/ci-config.yaml'
                        )

                        env.RUNTIME_VERSION = cfg.runtimeVersion

                        env.CI_COMMON_URL = cfg.ciCommon.url
                        env.CI_COMMON_BRANCH = cfg.ciCommon.branch

                        env.CI_ANT_URL = cfg.ciAnt.url
                        env.CI_ANT_BRANCH = cfg.ciAnt.branch

                        def supported = [
                            'linux:8:ol',
                            'linux:11:wlp',
                            'linux:25:ol',
                            'linux:25:wlp',
                            'windows:8:ol',
                            'windows:11:wlp',
                            'windows:25:ol',
                            'windows:25:wlp'
                        ]

                        def combo =
                            "${env.PLATFORM}:${env.JAVA_VERSION}:${env.RUNTIME}"

                        if (!supported.contains(combo)) {
                            error("Unsupported combination: ${combo}")
                        }

                        echo """
====================================================
Running: ${env.CELL_NAME}

ci.common
  URL:    ${env.CI_COMMON_URL}
  Branch: ${env.CI_COMMON_BRANCH}

ci.ant
  URL:    ${env.CI_ANT_URL}
  Branch: ${env.CI_ANT_BRANCH}

Runtime Version
  ${env.RUNTIME_VERSION}
====================================================
"""
                    }
                }
            }

            stage('Checkout ci.common') {

                steps {

                    echo "Checking out ci.common from ${env.CI_COMMON_URL} @ ${env.CI_COMMON_BRANCH}"

                    dir('ci.common') {
                        git(
                            url: env.CI_COMMON_URL,
                            branch: env.CI_COMMON_BRANCH
                        )
                    }
                }
            }

            stage('Checkout ci.ant') {

                steps {

                    echo "Checking out ci.ant from ${env.CI_ANT_URL} @ ${env.CI_ANT_BRANCH}"

                    dir('ci.ant') {
                        git(
                            url: env.CI_ANT_URL,
                            branch: env.CI_ANT_BRANCH
                        )
                    }
                }
            }

            stage('Configure Toolchains') {

                steps {

                    script {

                        def prefix =
                            env.PLATFORM == 'windows'
                                ? 'windows-jdk'
                                : 'jdk'

                        def jdk8Home =
                            tool(type: 'jdk', name: "${prefix}8")

                        def jdk11Home =
                            tool(type: 'jdk', name: "${prefix}11")

                        def jdk25Home =
                            tool(type: 'jdk', name: "${prefix}25")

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

                            sh(
                                label: "${env.CELL_NAME} | Configure Toolchains",
                                script: '''
                                    mkdir -p $HOME/.m2
                                    cp toolchains.xml $HOME/.m2/toolchains.xml
                                '''
                            )

                        } else {

                            bat(
                                label: "${env.CELL_NAME} | Configure Toolchains",
                                script: '''
                                    if not exist "%USERPROFILE%\\.m2" (
                                        mkdir "%USERPROFILE%\\.m2"
                                    )

                                    copy /Y toolchains.xml "%USERPROFILE%\\.m2\\toolchains.xml"
                                '''
                            )
                        }
                    }
                }
            }

            stage('Verify Java Environment') {

                steps {

                    withEnv([
                        "JAVA_HOME=${env.JAVA_HOME}",
                        "PATH+JDK=${env.JAVA_BIN}"
                    ]) {

                        script {

                            if (isUnix()) {

                                sh(
                                    label: "${env.CELL_NAME} | Verify Java",
                                    script: '''
                                        echo "JAVA_HOME=$JAVA_HOME"
                                        java -version
                                    '''
                                )

                            } else {

                                bat(
                                    label: "${env.CELL_NAME} | Verify Java",
                                    script: '''
                                        echo JAVA_HOME=%JAVA_HOME%
                                        java -version
                                    '''
                                )
                            }
                        }
                    }
                }
            }

            stage('Verify Toolchains') {

                steps {

                    script {

                        if (isUnix()) {

                            sh(
                                label: "${env.CELL_NAME} | Verify Toolchains",
                                script: '''
                                    echo "===== ~/.m2/toolchains.xml ====="
                                    cat $HOME/.m2/toolchains.xml
                                '''
                            )

                        } else {

                            bat(
                                label: "${env.CELL_NAME} | Verify Toolchains",
                                script: '''
                                    echo ===== toolchains.xml =====
                                    type "%USERPROFILE%\\.m2\\toolchains.xml"
                                '''
                            )
                        }
                    }
                }
            }

            stage('Install ci.ant') {

                options {
                    timeout(time: 15, unit: 'MINUTES')
                }

                steps {

                    withEnv([
                        "JAVA_HOME=${env.JAVA_HOME}",
                        "PATH+JDK=${env.JAVA_BIN}"
                    ]) {

                        script {

                            if (isUnix()) {

                                sh(
                                    label: "${env.CELL_NAME} | Install ci.ant",
                                    script: '''
                                        chmod +x mvnw

                                        ./mvnw -V clean install \
                                          -f ci.ant \
                                          --batch-mode \
                                          --no-transfer-progress \
                                          --errors \
                                          -DtrimStackTrace=false \
                                          -DskipTests
                                    '''
                                )

                            } else {

                                bat(
                                    label: "${env.CELL_NAME} | Install ci.ant",
                                    script: '''
                                        ci.ant\\mvnw.cmd -V clean install ^
                                          --batch-mode ^
                                          --no-transfer-progress ^
                                          --errors ^
                                          -DtrimStackTrace=false ^
                                          -DskipTests
                                    '''
                                )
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

                    withEnv([
                        "JAVA_HOME=${env.JAVA_HOME}",
                        "PATH+JDK=${env.JAVA_BIN}"
                    ]) {

                        script {

                            if (isUnix()) {

                                sh(
                                    label: "${env.CELL_NAME} | Install ci.common",
                                    script: '''
                                        ./mvnw -V clean install \
                                          -f ci.common \
                                          --batch-mode \
                                          --no-transfer-progress \
                                          --errors \
                                          -DtrimStackTrace=false \
                                          -DskipTests
                                    '''
                                )

                            } else {

                                bat(
                                    label: "${env.CELL_NAME} | Install ci.common",
                                    script: '''
                                        ci.common\\mvnw.cmd -V clean install ^
                                          --batch-mode ^
                                          --no-transfer-progress ^
                                          --errors ^
                                          -DtrimStackTrace=false ^
                                          -DskipTests
                                    '''
                                )
                            }
                        }
                    }
                }
            }

            stage('Java 17+ Integration Tests') {

                when {
                    expression {
                        !(env.JAVA_VERSION in ['8', '11'])
                    }
                }

                options {
                    timeout(time: 20, unit: 'MINUTES')
                }

                steps {

                    withEnv([
                        "JAVA_HOME=${env.JAVA_HOME}",
                        "PATH+JDK=${env.JAVA_BIN}"
                    ]) {

                        script {

                            def cmd =
                                '-Ponline-its ' +
                                '-Dinvoker.streamLogsOnFailures=true ' +
                                '-Dinvoker.test="*setup*,*springboot-3-*,*springboot-4-*,*compile-jsp-source-17-*,*toolchain-java-warning-jvmoption*" ' +
                                "-Druntime=${env.RUNTIME} " +
                                "-DruntimeVersion=${env.RUNTIME_VERSION}"

                            if (isUnix()) {

                                sh(
                                    label: "${env.CELL_NAME} | Java 17+ Tests",
                                    script: "./mvnw -V verify ${cmd}"
                                )

                            } else {

                                bat(
                                    label: "${env.CELL_NAME} | Java 17+ Tests",
                                    script: ".\\mvnw.cmd -V verify ${cmd}"
                                )
                            }
                        }
                    }
                }
            }

            stage('Full Verification Tests') {

                options {
                    timeout(time: 200, unit: 'MINUTES')
                }

                steps {

                    withEnv([
                        "JAVA_HOME=${env.JAVA_HOME}",
                        "PATH+JDK=${env.JAVA_BIN}"
                    ]) {

                        script {

                            def cmd =
                                '-Ponline-its ' +
                                '-Dinvoker.streamLogsOnFailures=true ' +
                                "-Druntime=${env.RUNTIME} " +
                                "-DruntimeVersion=${env.RUNTIME_VERSION}"

                            if (isUnix()) {

                                sh(
                                    label: "${env.CELL_NAME} | Full Verification",
                                    script: "./mvnw -V verify ${cmd}"
                                )

                            } else {

                                bat(
                                    label: "${env.CELL_NAME} | Full Verification",
                                    script: ".\\mvnw.cmd -V verify ${cmd}"
                                )
                            }
                        }
                    }
                }
            }
        }

        post {

            always {

                junit(
                    allowEmptyResults: true,
                    checksName: env.CELL_NAME,
                    testResults: '**/surefire-reports/TEST-*.xml,**/failsafe-reports/TEST-*.xml'
                )
            }
        }
    }
}

return this