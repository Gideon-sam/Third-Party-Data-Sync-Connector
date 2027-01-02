import {
  Alert,
  Autocomplete,
  Button,
  Code,
  Group,
  Loader,
  Select,
  SimpleGrid,
  Stack,
  Text,
  ThemeIcon,
  Title,
} from '@mantine/core'
import { useEffect, useState } from 'react'
import { useParams } from 'react-router-dom'
import { getConnection, getMappings, previewMappings, saveMappings, testConnection } from '../api'
import type { Connection, MappingRow, Preview } from '../types'

const OUR_FIELDS = ['external_id', 'name', 'email', 'city', 'company', 'amount', 'joined_on']
const TRANSFORMS = ['none', 'trim', 'lower', 'to_number', 'to_date']

function MappingPage() {
  // 1. Keep
  const id = useParams().id!
  const [connection, setConnection] = useState<Connection | null>(null)
  const [rows, setRows] = useState<MappingRow[]>([])
  const [preview, setPreview] = useState<Preview | null>(null)
  const [errorMessage, setErrorMessage] = useState('')
  const [goodMessage, setGoodMessage] = useState('')
  const [busy, setBusy] = useState(false)

  // 2. Call
  async function loadPage() {
    try {
      const loaded = await getConnection(id)
      const savedRows = await getMappings(id)
      if (savedRows.length === 0) {
        // Every mapping needs this row, so we start with it
        savedRows.push({ externalField: loaded.externalKeyField, localField: 'external_id', transform: 'none' })
      }
      setRows(savedRows)
      setConnection(loaded)
      setPreview(await testConnection(id)) // shows which fields the partner has
    } catch (error) {
      setErrorMessage((error as Error).message)
    }
  }

  useEffect(() => {
    loadPage()
  }, [id])

  async function handlePreview() {
    clearMessages()
    setBusy(true)
    try {
      setPreview(await previewMappings(id, rows))
    } catch (error) {
      setErrorMessage((error as Error).message)
    }
    setBusy(false)
  }

  async function handleSave() {
    clearMessages()
    setBusy(true)
    try {
      await saveMappings(id, rows)
      setGoodMessage('Saved')
    } catch (error) {
      setErrorMessage((error as Error).message)
    }
    setBusy(false)
  }

  function clearMessages() {
    setErrorMessage('')
    setGoodMessage('')
  }

  // The 3 ways to change the list. Each one makes a new list, so React sees the change
  function addRow() {
    setRows([...rows, { externalField: '', localField: 'name', transform: 'none' }])
  }

  function removeRow(index: number) {
    setRows(rows.filter((_, i) => i !== index))
  }

  function changeRow(index: number, newRow: MappingRow) {
    setRows(rows.map((row, i) => (i === index ? newRow : row)))
  }

  // 3. Show
  if (connection === null) {
    return errorMessage ? <Alert color="red">{errorMessage}</Alert> : <Loader />
  }

  const partnerFields = preview?.original ? fieldNames(preview.original) : []

  return (
    <Stack>
      <Title order={2}>Mapping for {connection.name}</Title>
      <Text>
        The key field <b>{connection.externalKeyField}</b> must go to external_id. For a field inside another one, use a
        dot, such as address.city
      </Text>

      <Group wrap="nowrap" align="flex-start">
        <Stack>
          {rows.map((row, index) => (
            <Group key={index} align="end">
              <Autocomplete
                label="Partner field"
                placeholder="Pick or type"
                data={partnerFields}
                value={row.externalField}
                onChange={(value) => changeRow(index, { ...row, externalField: value })}
              />
              <Select
                label="Our field"
                data={OUR_FIELDS}
                allowDeselect={false}
                value={row.localField}
                onChange={(value) => changeRow(index, { ...row, localField: value ?? '' })}
              />
              <Select
                label="Change"
                data={TRANSFORMS}
                allowDeselect={false}
                value={row.transform}
                onChange={(value) => changeRow(index, { ...row, transform: value ?? '' })}
              />
              <Button variant="light" color="red" onClick={() => removeRow(index)}>
                Remove
              </Button>
            </Group>
          ))}

          <Group>
            <Button variant="light" onClick={addRow}>
              Add row
            </Button>
            <Button variant="light" onClick={handlePreview} loading={busy}>
              Preview
            </Button>
            <Button onClick={handleSave} loading={busy}>
              Save
            </Button>
          </Group>
        </Stack>

        {/* Shows where the data goes: from the partner to us. Only on wide screens */}
        <Stack className="flow-card" align="center" mx="auto" visibleFrom="lg">
          {connection.name === 'Salesforce' ? (
            <img src="/salesforce-logo.png" alt="Salesforce" width={120} />
          ) : (
            <Title order={3}>{connection.name}</Title>
          )}
          <ThemeIcon radius="xl" size="lg">
            ↓
          </ThemeIcon>
          <img src="/growfin-logo.png" alt="Growfin" width={90} />
        </Stack>
      </Group>

      {errorMessage && <Alert color="red">{errorMessage}</Alert>}
      {goodMessage && <Alert color="green">{goodMessage}</Alert>}

      {preview && preview.original === null && <Text>The partner has no records yet.</Text>}
      {preview && preview.original !== null && (
        <SimpleGrid cols={{ base: 1, sm: 2 }}>
          <div>
            <Title order={4}>Partner's record</Title>
            <Code block>{JSON.stringify(preview.original, null, 2)}</Code>
          </div>
          <div>
            <Title order={4}>After mapping</Title>
            <Code block>{JSON.stringify(preview.mapped, null, 2)}</Code>
          </div>
        </SimpleGrid>
      )}
    </Stack>
  )
}

/** All field names of a record: {id: 1, address: {city: "Salem"}} gives ["id", "address.city"] */
function fieldNames(record: object, prefix = ''): string[] {
  const names: string[] = []
  for (const [name, value] of Object.entries(record)) {
    if (value !== null && typeof value === 'object') {
      names.push(...fieldNames(value, prefix + name + '.')) // look inside, such as address
    } else {
      names.push(prefix + name)
    }
  }
  return names
}

export default MappingPage
