import { Alert, Button, Modal, NumberInput, Stack, Switch, TextInput } from '@mantine/core'
import { useState } from 'react'
import { createConnection, updateConnection } from '../api'
import type { Connection } from '../types'

// What the Dashboard gives us
type Props = {
  //i need a connection to edit or create if not given 
  connection: Connection | null // null = add a new one
  onSaved: () => void
  onClose: () => void
}

function ConnectionForm({ connection, onSaved, onClose }: Props) {
  // 1. Keep: starts with the old values when we edit
  const [name, setName] = useState(connection?.name ?? '')
  const [baseUrl, setBaseUrl] = useState(connection?.baseUrl ?? '')
  const [resourcePath, setResourcePath] = useState(connection?.resourcePath ?? '')
  const [externalKeyField, setExternalKeyField] = useState(connection?.externalKeyField ?? 'id')
  const [intervalMinutes, setIntervalMinutes] = useState(connection?.intervalMinutes ?? 30)
  const [active, setActive] = useState(connection?.active ?? true)
  const [errorMessage, setErrorMessage] = useState('')
  const [saving, setSaving] = useState(false)

  // 2. Call
  async function handleSave() {
    setErrorMessage('')
    setSaving(true)
    const input = { name, baseUrl, resourcePath, externalKeyField, intervalMinutes, active }
    try {
      if (connection === null) {
        await createConnection(input)
      } else {
        await updateConnection(connection.id, input)
      }
      onSaved()
    } catch (error) {
      setErrorMessage((error as Error).message)
      setSaving(false)
    }
  }

  // 3. Show
  return (
    <Modal opened onClose={onClose} title={connection === null ? 'Add connection' : 'Edit connection'}>
      <form
        onSubmit={(event) => {
          //without prevent Default When a form is 
          // submitted, the browser normally reloads the whole page
          event.preventDefault()
          handleSave()
        }}
      >
        <Stack>
          <TextInput label="Name" required value={name} onChange={(event) => setName(event.target.value)} />
          <TextInput
            label="Base URL"
            placeholder="https://jsonplaceholder.typicode.com"
            required
            value={baseUrl}
            onChange={(event) => setBaseUrl(event.target.value)}
          />
          <TextInput
            label="Path"
            placeholder="/users"
            required
            value={resourcePath}
            onChange={(event) => setResourcePath(event.target.value)}
          />
          <TextInput
            label="Key field"
            description="The partner field that is different for every record"
            required
            value={externalKeyField}
            onChange={(event) => setExternalKeyField(event.target.value)}
          />
          <NumberInput
            label="Sync every ... minutes"
            min={5}
            required
            value={intervalMinutes}
            onChange={(value) => setIntervalMinutes(Number(value))}
          />
          <Switch
            label="Sync automatically"
            checked={active}
            onChange={(event) => setActive(event.target.checked)}
          />
          {errorMessage && <Alert color="red">{errorMessage}</Alert>}
          <Button type="submit" loading={saving}>
            Save
          </Button>
        </Stack>
      </form>
    </Modal>
  )
}

export default ConnectionForm
