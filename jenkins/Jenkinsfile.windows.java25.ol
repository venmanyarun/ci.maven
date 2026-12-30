pipeline {

    agent none

    options {
        disableConcurrentBuilds(abortPrevious: true)
    }

    stages {

        stage('Build') {

            steps {

                script {
                    runOnAvailableWindowsAgent(
                        platform: 'windows',
                        javaVersion: '25',
                        runtime: 'ol'
                    )
                }
            }
        }
    }
}

// Acquires an exclusive lock on an available Windows agent before executing the pipeline.
def runOnAvailableWindowsAgent(Map config) {
    def started = false

    timeout(time: 16, unit: 'HOURS') {

        while (!started) {

            for (agentName in nodesByLabel(label: 'common-components-windows', offline: false)) {

                if (started) {
                    break
                }

                def candidate = agentName

                lock(resource: "ci-maven-agent-${candidate}", skipIfLocked: true) {

                    started = true

                    node(candidate) {

                        checkout scm

                        load('jenkins/buildPipeline.groovy').run(config)
                    }
                }
            }

            if (!started) {
                echo 'All Windows agents are in use by other ci.maven jobs; retrying in 30s'
                sleep(time: 30, unit: 'SECONDS')
            }
        }
    }
}
