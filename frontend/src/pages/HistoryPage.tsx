import { Alert, Button, Group, Loader, Pagination, Select, Stack, Table, Text, TextInput, Title } from '@mantine/core'
import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { getConnections, getRuns, tryAgain } from '../api'
import StatusBadge from '../components/StatusBadge'
import type { Connection, Run } from '../types'

const NO_FILTERS = { connectionId: '', trigger: '', status: '', from: '', to: '' }

function HistoryPage() {
  // 1. Keep
  const [runs, setRuns] = useState<Run[]>([])
  const [connections, setConnections] = useState<Connection[]>([])
  const [filters, setFilters] = useState(NO_FILTERS)
  const [page, setPage] = useState(1)
  const [totalPages, setTotalPages] = useState(1)
  const [loading, setLoading] = useState(true)
  const [errorMessage, setErrorMessage] = useState('')
  const navigate = useNavigate()

  // 2. Call
  async function loadRuns() {
    setErrorMessage('')
    try {
      const result = await getRuns(filters, page)
      setRuns(result.content)
      setTotalPages(result.page.totalPages)
    } catch (error) {
      setErrorMessage((error as Error).message)
    }
    setLoading(false)
  }

  // We need the connections for their names (the first 100)
  async function loadConnections() {
    try {
      const result = await getConnections(1, 100)
      setConnections(result.content)
    } catch (error) {
      setErrorMessage((error as Error).message)
    }
  }

  // Once, when the screen opens
  useEffect(() => {
    loadConnections()
  }, [])

  // When the screen opens, and when a filter or the page number changes
  useEffect(() => {
    loadRuns()
  }, [filters, page])

  async function handleTryAgain(run: Run) {
    try {
      const result = await tryAgain(run.id)
      navigate(`/runs/${result.runId}`)
    } catch (error) {
      setErrorMessage((error as Error).message)
    }
  }

  // changeFilter('status', 'FAILED') keeps the other filters and changes only the status
  function changeFilter(name: string, value: string | null) {
    setFilters({ ...filters, [name]: value ?? '' })
    setPage(1)
  }

  function nameOf(connectionId: number) {
    const connection = connections.find((one) => one.id === connectionId)
    return connection ? connection.name : `Connection ${connectionId}`
  }

  // 3. Show
  return (
    <Stack>
      <Title order={2}>Sync history</Title>

      <Group>
        <Select
          label="Connection"
          placeholder="All"
          clearable
          data={connections.map((connection) => ({ value: String(connection.id), label: connection.name }))}
          value={filters.connectionId || null}
          onChange={(value) => changeFilter('connectionId', value)}
        />
        <Select
          label="Status"
          placeholder="All"
          clearable
          data={['RUNNING', 'DONE', 'FAILED']}
          value={filters.status || null}
          onChange={(value) => changeFilter('status', value)}
        />
        <Select
          label="Started by"
          placeholder="All"
          clearable
          data={['MANUAL', 'SCHEDULED']}
          value={filters.trigger || null}
          onChange={(value) => changeFilter('trigger', value)}
        />
        <TextInput
          label="From (UTC)"
          type="date"
          value={filters.from}
          onChange={(event) => changeFilter('from', event.target.value)}
        />
        <TextInput
          label="To (UTC)"
          type="date"
          value={filters.to}
          onChange={(event) => changeFilter('to', event.target.value)}
        />
      </Group>

      {errorMessage && <Alert color="red">{errorMessage}</Alert>}
      {loading && <Loader />}
      {!loading && !errorMessage && runs.length === 0 && <Text>No syncs found.</Text>}

      {runs.length > 0 && (
        <Table.ScrollContainer minWidth={900}>
          <Table>
            <Table.Thead>
              <Table.Tr>
                <Table.Th>Sync</Table.Th>
                <Table.Th>Connection</Table.Th>
                <Table.Th>Status</Table.Th>
                <Table.Th>Started by</Table.Th>
                <Table.Th>Started</Table.Th>
                <Table.Th>Created</Table.Th>
                <Table.Th>Updated</Table.Th>
                <Table.Th>Unchanged</Table.Th>
                <Table.Th>Bad</Table.Th>
                <Table.Th>Actions</Table.Th>
              </Table.Tr>
            </Table.Thead>
            <Table.Tbody>
              {runs.map((run) => (
                <Table.Tr key={run.id}>
                  <Table.Td>{run.id}</Table.Td>
                  <Table.Td>{nameOf(run.connectionId)}</Table.Td>
                  <Table.Td>
                    <StatusBadge status={run.status} />
                  </Table.Td>
                  <Table.Td>{run.trigger}</Table.Td>
                  <Table.Td>{new Date(run.startedAt).toLocaleString()}</Table.Td>
                  <Table.Td>{run.created}</Table.Td>
                  <Table.Td>{run.updated}</Table.Td>
                  <Table.Td>{run.unchanged}</Table.Td>
                  <Table.Td>{run.failed}</Table.Td>
                  <Table.Td>
                    <Group gap="xs" wrap="nowrap">
                      <Button size="xs" variant="light" component={Link} to={`/runs/${run.id}`}>
                        Details
                      </Button>
                      {run.status === 'FAILED' && (
                        <Button size="xs" onClick={() => handleTryAgain(run)}>
                          Try again
                        </Button>
                      )}
                    </Group>
                  </Table.Td>
                </Table.Tr>
              ))}
            </Table.Tbody>
          </Table>
        </Table.ScrollContainer>
      )}

      {totalPages > 1 && <Pagination value={page} onChange={setPage} total={totalPages} />}
    </Stack>
  )
}

export default HistoryPage
