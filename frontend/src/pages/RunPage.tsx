import { Alert, Button, Card, Group, Loader, Pagination, Stack, Table, Text, Timeline, Title } from '@mantine/core'
import { useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { getRun, getRunErrors, tryAgain } from '../api'
import StatusBadge from '../components/StatusBadge'
import type { Run, RunError } from '../types'

function RunPage() {
  // 1. Keep
  //Tell TypeScript: "I'm sure it's there"
  const id = useParams().id! // from the URL: /runs/5 gives "5"
  const [run, setRun] = useState<Run | null>(null)
  const [badRecords, setBadRecords] = useState<RunError[]>([])
  const [badPage, setBadPage] = useState(1)
  const [badTotalPages, setBadTotalPages] = useState(1)
  const [errorMessage, setErrorMessage] = useState('')
  const navigate = useNavigate()
  const isRunning = run?.status === 'RUNNING'

  // 2. Call
  async function loadRun() {
    try {
      setRun(await getRun(id))
      setErrorMessage('')
    } catch (error) {
      setErrorMessage((error as Error).message)
    }
  }

  async function loadBadRecords() {
    try {
      const result = await getRunErrors(id, badPage)
      setBadRecords(result.content)
      setBadTotalPages(result.page.totalPages)
    } catch (error) {
      setErrorMessage((error as Error).message)
    }
  }

  // When the screen opens
  useEffect(() => {
    loadRun()
  }, [id])

  // While the sync runs: ask again every 2 seconds
  useEffect(() => {
    if (!isRunning) {
      return
    }
    const timer = setInterval(loadRun, 2000)
    return () => clearInterval(timer) // stop when it is finished, or when we leave the screen
  }, [id, isRunning])

  // When the screen opens, when the sync ends, and when the page number changes
  useEffect(() => {
    loadBadRecords()
  }, [id, isRunning, badPage])

  async function handleTryAgain() {
    try {
      const result = await tryAgain(Number(id))
      setBadPage(1)
      navigate(`/runs/${result.runId}`)
    } catch (error) {
      setErrorMessage((error as Error).message)
    }
  }

  // 3. Show
  if (run === null) {
    return errorMessage ? <Alert color="red">{errorMessage}</Alert> : <Loader />
  }

  return (
    <Stack>
      <Group>
        <Title order={2}>Sync {run.id}</Title>
        <StatusBadge status={run.status} />
        {run.status === 'FAILED' && <Button onClick={handleTryAgain}>Try again</Button>}
      </Group>

      {errorMessage && <Alert color="red">{errorMessage}</Alert>}

      <Card withBorder>
        <Timeline active={isRunning ? 1 : 2} color={run.status === 'FAILED' ? 'red' : 'blue'}>
          <Timeline.Item title="Sync started">
            <Text size="sm">{new Date(run.startedAt).toLocaleString()}</Text>
            <Text size="sm">{run.trigger === 'MANUAL' ? 'Started by a user' : 'Started by the timer'}</Text>
          </Timeline.Item>

          <Timeline.Item title={isRunning ? 'Syncing records...' : 'Records synced'}>
            <Text size="sm">
              {run.fetched} fetched, last page {run.lastPage}
            </Text>
            <Text size="sm">
              {run.created} created, {run.updated} updated, {run.unchanged} unchanged, {run.failed} bad
            </Text>
            {isRunning && run.attempt > 0 && (
              <Text size="sm" c="orange">
                The last call failed. Retry {run.attempt} of 3
              </Text>
            )}
          </Timeline.Item>

          <Timeline.Item title={isRunning ? 'Finish' : run.status}>
            {run.finishedAt && <Text size="sm">{new Date(run.finishedAt).toLocaleString()}</Text>}
            {run.lastError && (
              <Text size="sm" c="red">
                {run.lastError}
              </Text>
            )}
          </Timeline.Item>
        </Timeline>
      </Card>

      <Title order={3}>Bad records</Title>
      {badRecords.length === 0 && <Text>{isRunning ? 'Shown when the sync ends' : 'No bad records'}</Text>}
      {badRecords.length > 0 && (
        <Table.ScrollContainer minWidth={400} className="table-box">
          <Table>
            <Table.Thead>
              <Table.Tr>
                <Table.Th>Partner ID</Table.Th>
                <Table.Th>Why it was not saved</Table.Th>
              </Table.Tr>
            </Table.Thead>
            <Table.Tbody>
              {badRecords.map((record, index) => (
                <Table.Tr key={index}>
                  <Table.Td>{record.externalId ?? 'Missing'}</Table.Td>
                  <Table.Td>{record.message}</Table.Td>
                </Table.Tr>
              ))}
            </Table.Tbody>
          </Table>
        </Table.ScrollContainer>
      )}
      {badTotalPages > 1 && <Pagination value={badPage} onChange={setBadPage} total={badTotalPages} />}
    </Stack>
  )
}

export default RunPage
