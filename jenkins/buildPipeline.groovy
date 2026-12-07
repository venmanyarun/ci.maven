def run(Map config) {

    pipeline {

        agent {
            label config.platform == 'windows' ? 'windows' : ''
        }

        parameters {

            string(
                name: 'CI_COMMON_URL',
                defaultValue: 'https://github.com/OpenLiberty/ci.common.git',
                description: 'ci.common repository URL'
            )

            string(
                name: 'CI_COMMON_BRANCH',
                defaultValue: 'main',
                description: 'ci.common branch'
            )

            string(
                name: 'CI_ANT_URL',
                defaultValue: 'https://github.com/OpenLiberty/ci.ant.git',
                description: 'ci.ant repository URL'
            )

            string(
                name: 'CI_ANT_BRANCH',
                defaultValue: 'main',
                description: 'ci.ant branch'
            )
        }

        options {
            timeout(time: 300, unit: 'MINUTES')
            disableConcurrentBuilds()
        }

        environment {

            PLATFORM = "${config.platform}"
            JAVA_VERSION = "${config.javaVersion}"
            RUNTIME = "${config.runtime}"
            RUNTIME_VERSION = '26.0.0.6'
            CELL_NAME = "${config.platform} | Java ${config.javaVersion} | ${config.runtime}"
        }

        stages {

            stage('Initialize') {

                steps {
                    echo "Running ${env.CELL_NAME}"
                }
            }

            stage('Checkout Project') {

                steps {
                    checkout scm
                }
            }

            stage('Checkout ci.common') {

                steps {
                    dir('ci.common') {
                        git url: params.CI_COMMON_URL,
                            branch: params.CI_COMMON_BRANCH
                    }
                }
            }

            stage('Checkout ci.ant') {

                steps {
                    dir('ci.ant') {
                        git url: params.CI_ANT_URL,
                            branch: params.CI_ANT_BRANCH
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

                        def jdk8Home = tool(
                            type: 'jdk',
                            name: "${prefix}8"
                        )

                        def jdk11Home = tool(
                            type: 'jdk',
                            name: "${prefix}11"
                        )

                        def jdk25Home = tool(
                            type: 'jdk',
                            name: "${prefix}25"
                        )

                        def jdks = [
                            '8' : jdk8Home,
                            '11': jdk11Home,
                            '25': jdk25Home
                        ]

                        env.JAVA_HOME = jdks[env.JAVA_VERSION]

                        env.JAVA_BIN = isUnix()
                            ? "${env.JAVA_HOME}/bin"
                            : "${env.JAVA_HOME}\\bin"

                        writeFile(
                            file: 'toolchains.xml',
                            text: """<?xml version="1.0" encoding="UTF-8"?>
<toolchains>
  <toolchain>
    <type>jdk</type>
    <provides><version>8</version></provides>
    <configuration>
      <jdkHome>${jdk8Home}</jdkHome>
    </configuration>
  </toolchain>

  <toolchain>
    <type>jdk</type>
    <provides><version>11</version></provides>
    <configuration>
      <jdkHome>${jdk11Home}</jdkHome>
    </configuration>
  </toolchain>

  <toolchain>
    <type>jdk</type>
    <provides><version>25</version></provides>
    <configuration>
      <jdkHome>${jdk25Home}</jdkHome>
    </configuration>
  </toolchain>
</toolchains>
"""
                        )

                        if (isUnix()) {

                            sh(
                                label: "${env.CELL_NAME} | Toolchains",
                                script: '''
                                    mkdir -p $HOME/.m2
                                    cp toolchains.xml $HOME/.m2/toolchains.xml

                                    echo "===== toolchains.xml ====="
                                    cat $HOME/.m2/toolchains.xml
                                '''
                            )

                        } else {

                            bat(
                                label: "${env.CELL_NAME} | Toolchains",
                                script: '''
                                    if not exist "%USERPROFILE%\\.m2" (
                                        mkdir "%USERPROFILE%\\.m2"
                                    )

                                    copy /Y toolchains.xml "%USERPROFILE%\\.m2\\toolchains.xml"

                                    type "%USERPROFILE%\\.m2\\toolchains.xml"
                                '''
                            )
                        }
                    }
                }
            }

            stage('Install ci.ant') {

                steps {

                    script {

                        withEnv([
                            "JAVA_HOME=${env.JAVA_HOME}",
                            "PATH+JDK=${env.JAVA_BIN}"
                        ]) {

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

                steps {

                    script {

                        withEnv([
                            "JAVA_HOME=${env.JAVA_HOME}",
                            "PATH+JDK=${env.JAVA_BIN}"
                        ]) {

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
                    env.JAVA_VERSION != '8' &&
                    env.JAVA_VERSION != '11'
                    }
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

                                sh(
                                    label: "${env.CELL_NAME} | Java 17+ Integration Tests",
                                    script: "./mvnw -V verify ${cmd}"
                                )

                            } else {

                                bat(
                                    label: "${env.CELL_NAME} | Java 17+ Integration Tests",
                                    script: ".\\mvnw.cmd -V verify ${cmd}"
                                )
                            }
                        }
                    }
                }
            }

            stage('Full Verification Tests') {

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
                    testResults: '**/TEST-*.xml',
                    checksName: env.CELL_NAME
                )
            }
        }
    }
}

return this