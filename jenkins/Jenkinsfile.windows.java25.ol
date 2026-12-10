pipeline {

    agent { label 'common-components-windows' }

    options {
        disableConcurrentBuilds(abortPrevious: true)
        // The default checkout runs before any stage, so git cannot be told about long paths first.
        // Some test projects have paths over the 260-character Windows limit; check out explicitly
        // after enabling core.longpaths.
        skipDefaultCheckout(true)
    }

    stages {

        stage('Checkout') {

            steps {

                // Best effort: if git is not on PATH this is skipped and the checkout below decides the result.
                bat(returnStatus: true, script: 'git config --global core.longpaths true')
                checkout scm
            }
        }

        stage('Build') {

            steps {

                script {

                    load('jenkins/buildPipeline.groovy').run(
                        platform: 'windows',
                        javaVersion: '25',
                        runtime: 'ol'
                    )
                }
            }
        }
    }
}
