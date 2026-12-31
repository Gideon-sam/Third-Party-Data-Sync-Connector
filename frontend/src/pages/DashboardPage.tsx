import { Alert, Badge, Button, Group, Loader, Pagination, Stack, Table, Text, Title } from '@mantine/core'
import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { deleteConnection, getConnections, startSync, testConnection } from '../api'
import StatusBadge from '../components/StatusBadge'
import type { Connection } from '../types'
import ConnectionForm from './ConnectionForm'

const PAGE_SIZE = 20

function DashboardPage() {
  // 1. Keep
  const [connections, setConnections] = useState<Connection[]>([])
  const [page, setPage] = useState(1)
  const [totalPages, setTotalPages] = useState(1)
  const [loading, setLoading] = useState(true)
  const [errorMessage, setErrorMessage] = useState('')
  const [goodMessage, setGoodMessage] = useState('')
  const [formOpen, setFormOpen] = useState(false)
  const [editing, setEditing] = useState<Connection | null>(null) // null = a new connection
  const navigate = useNavigate()

  // 2. Call
  async function loadConnections() {
    try {
      const result = await getConnections(page, PAGE_SIZE)
      setConnections(result.content)
      setTotalPages(result.page.totalPages)
    } catch (error) {
      setErrorMessage((error as Error).message)
    }
    setLoading(false)
  }

  // Runs when the screen opens, and when the page number changes
  useEffect(() => {
    loadConnections()
  }, [page])

  async function handleSync(connection: Connection) {
    clearMessages()
    try {
      const result = await startSync(connection.id)
      navigate(`/runs/${result.runId}`)
    } catch (error) {
      setErrorMessage(`${connection.name}: ${(error as Error).message}`)
    }
  }

  async function handleTest(connection: Connection) {
    clearMessages()
    try {
      await testConnection(String(connection.id))
      setGoodMessage(`${connection.name}: the connection works`)
    } catch (error) {
      setErrorMessage(`${connection.name}: ${(error as Error).message}`)
    }
  }

  async function handleDelete(connection: Connection) {
    if (!window.confirm(`Delete ${connection.name} and all its records?`)) {
      return
    }
    clearMessages()
    try {
      await deleteConnection(connection.id)
      loadConnections()
    } catch (error) {
      setErrorMessage(`${connection.name}: ${(error as Error).message}`)
    }
  }

  function clearMessages() {
    setErrorMessage('')
    setGoodMessage('')
  }

  function openForm(connection: Connection | null) {
    clearMessages()
    setEditing(connection)
    setFormOpen(true)
  }

  function handleSaved() {
    setFormOpen(false)
    setGoodMessage('Saved')
    loadConnections()
  }

  // 3. Show
  return (
    <Stack>
      <Group justify="space-between">
        <Title order={2}>Connections</Title>
        <Button onClick={() => openForm(null)}>Add connection</Button>
      </Group>

      {errorMessage && <Alert color="red">{errorMessage}</Alert>}
      {goodMessage && <Alert color="green">{goodMessage}</Alert>}
      {loading && <Loader />}
      {!loading && !errorMessage && connections.length === 0 && <Text>No connections yet. Add your first one.</Text>}

      {connections.length > 0 && (
        <Table.ScrollContainer minWidth={900}>
          <Table>
            <Table.Thead>
              <Table.Tr>
                <Table.Th>Name</Table.Th>
                <Table.Th>Sync every</Table.Th>
                <Table.Th>Last sync</Table.Th>
                <Table.Th>Records</Table.Th>
                <Table.Th>Actions</Table.Th>
              </Table.Tr>
            </Table.Thead>
            <Table.Tbody>
              {connections.map((connection) => (
                <Table.Tr key={connection.id}>
                  <Table.Td>
                    {connection.name} {!connection.active && <Badge color="gray">Paused</Badge>}
                  </Table.Td>
                  <Table.Td>{connection.intervalMinutes} min</Table.Td>
                  <Table.Td>
                    {connection.lastRun ? (
                      <Link to={`/runs/${connection.lastRun.id}`}>
                        <StatusBadge status={connection.lastRun.status} />
                      </Link>
                    ) : (
                      'Never'
                    )}
                  </Table.Td>
                  <Table.Td>
                    {connection.lastRun && `${connection.lastRun.fetched} fetched, ${connection.lastRun.failed} bad`}
                  </Table.Td>
                  <Table.Td>
                    <Group gap="xs" wrap="nowrap">
                      <Button size="xs" onClick={() => handleSync(connection)}>
                        Sync now
                      </Button>
                      <Button size="xs" variant="light" onClick={() => handleTest(connection)}>
                        Test
                      </Button>
                      <Button size="xs" variant="light" component={Link} to={`/connections/${connection.id}/mapping`}>
                        Mapping
                      </Button>
                      <Button size="xs" variant="light" onClick={() => openForm(connection)}>
                        Edit
                      </Button>
                      <Button size="xs" variant="light" color="red" onClick={() => handleDelete(connection)}>
                        Delete
                      </Button>
                    </Group>
                  </Table.Td>
                </Table.Tr>
              ))}
            </Table.Tbody>
          </Table>
        </Table.ScrollContainer>
      )}

      {totalPages > 1 && <Pagination value={page} onChange={setPage} total={totalPages} />}

      {formOpen && (
        <ConnectionForm connection={editing} onSaved={handleSaved} onClose={() => setFormOpen(false)} />
      )}
    </Stack>
  )
}

export default DashboardPage
