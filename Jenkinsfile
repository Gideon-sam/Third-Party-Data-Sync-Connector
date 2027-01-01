// The Jenkins machine needs: Linux, Docker, Java 17, Maven and Node 24.
// Two Jenkins credentials are needed (README, "Jenkins"):
//   data-sync-env           a secret file: the .env file
//   data-sync-e2e-password  a secret text: the admin password
pipeline {
    agent any

    environment {
        // Its own containers and data, so it never touches the normal ones
        COMPOSE_PROJECT_NAME = 'data-sync-ci'
    }

    stages {
        stage('Backend: build, tests, coverage') {
            steps {
                dir('backend') {
                    sh 'mvn -B clean verify'
                }
            }
        }

        stage('Backend: mutation check') {
            steps {
                dir('backend') {
                    sh 'mvn -B pitest:mutationCoverage'
                }
            }
        }

        stage('Frontend: lint and build') {
            steps {
                dir('frontend') {
                    sh 'npm ci'
                    sh 'npm run lint'
                    sh 'npm run build'
                }
            }
        }

        stage('Start the app with seed data') {
            steps {
                withCredentials([file(credentialsId: 'data-sync-env', variable: 'ENV_FILE')]) {
                    sh 'cp "$ENV_FILE" .env'
                }
                sh 'docker compose up -d --build --wait'
                sh 'docker compose exec -T mysql sh /seed/seed.sh'
            }
        }

        stage('E2E tests, 3 times in a row') {
            steps {
                dir('e2e') {
                    sh 'npm ci'
                    sh 'npx playwright install --with-deps chromium'
                    withCredentials([string(credentialsId: 'data-sync-e2e-password', variable: 'E2E_PASSWORD')]) {
                        sh 'npm test && npm test && npm test'
                    }
                }
            }
        }
    }

    post {
        always {
            junit allowEmptyResults: true, testResults: 'backend/target/surefire-reports/*.xml'
            archiveArtifacts allowEmptyArchive: true,
                artifacts: 'backend/target/site/jacoco/**, backend/target/pit-reports/**, e2e/playwright-report/**'
            sh 'docker compose down -v || true'
            sh 'rm -f .env'
        }
    }
}
