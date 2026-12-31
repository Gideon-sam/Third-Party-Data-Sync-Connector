import { Alert, Button, Card, Center, PasswordInput, Stack, TextInput, Title } from '@mantine/core'
import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { login } from '../api'

function LoginPage() {
  // 1. Keep

  /*
  - username → Current value.
- setUsername → Function to update the value.
- '' → Initial value (empty string)
  */

  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [errorMessage, setErrorMessage] = useState('')
  const [loading, setLoading] = useState(false)
  const navigate = useNavigate()

  // 2. Call
  async function handleLogin() {
    setErrorMessage('')
    setLoading(true)
    try {
      await login(username, password)
      navigate('/')
    } catch (error) {
      setErrorMessage((error as Error).message)
    }
    setLoading(false)
  }

  // 3. Show
  return (
    <Center className="login-page">
      <img src="/growfin-logo.png" alt="Growfin" className="login-logo" />
      <Card withBorder shadow="sm" padding="xl" radius="md" w={440}>
        <form
          onSubmit={(event) => {
            event.preventDefault() // stops the browser from reloading the page
            handleLogin()
          }}
        >
          <Stack>
            <Title order={3} ta="center">
              Third Party Data Sync Connector
            </Title>
            <TextInput
              label="Username"
              required
              value={username}
              onChange={(event) => setUsername(event.target.value)}
            />
            <PasswordInput
              label="Password"
              required
              value={password}
              onChange={(event) => setPassword(event.target.value)}
            />
            {errorMessage && <Alert color="red">{errorMessage}</Alert>}
            <Button type="submit" loading={loading}>
              Login
            </Button>
          </Stack>
        </form>
      </Card>
    </Center>
  )
}

export default LoginPage
