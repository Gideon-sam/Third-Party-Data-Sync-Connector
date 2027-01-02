// The only file that calls our backend
import type { Connection, ConnectionInput, MappingRow, Page, Preview, Run, RunError, RunFilters } from './types'

// ---------- Login ----------

export async function login(username: string, password: string) {
  const response = await fetch('/api/auth/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password }),
  })
  const data = await readReply(response)

  // Kept until the tab is closed, so a refresh does not log us out
  sessionStorage.setItem('token', data.token)
}

export function logout() {
  sessionStorage.removeItem('token')
  window.location.href = '/login'
}

// ---------- Connections ----------

export function getConnections(page: number, size: number): Promise<Page<Connection>> {
  // Our pages start at 1, the backend starts at 0
  return callApi('GET', `/connections?page=${page - 1}&size=${size}`)
}

export function getConnection(id: string): Promise<Connection> {
  return callApi('GET', `/connections/${id}`)
}

export function createConnection(connection: ConnectionInput): Promise<Connection> {
  return callApi('POST', '/connections', connection)
}

export function updateConnection(id: number, connection: ConnectionInput): Promise<Connection> {
  return callApi('PUT', `/connections/${id}`, connection)
}

export function deleteConnection(id: number): Promise<void> {
  return callApi('DELETE', `/connections/${id}`)
}

/** Downloads all saved records. A normal link cannot send our token, so we use fetch. */
export async function exportCsv(connection: Connection) {
  const response = await fetch(`/api/connections/${connection.id}/records.csv`, {
    headers: { Authorization: 'Bearer ' + sessionStorage.getItem('token') },
  })
  if (response.status === 401) {
    logout()
  }
  if (!response.ok) {
    await readReply(response) // throws the error message
  }
  const link = document.createElement('a')
  link.href = URL.createObjectURL(await response.blob())
  link.download = `${connection.name}.csv`
  link.click()
}

// ---------- Mappings ----------

export function getMappings(connectionId: string): Promise<MappingRow[]> {
  return callApi('GET', `/connections/${connectionId}/mappings`)
}

export function saveMappings(connectionId: string, mappings: MappingRow[]): Promise<MappingRow[]> {
  return callApi('PUT', `/connections/${connectionId}/mappings`, { mappings })
}

/** Calls the partner once and shows its first record. Uses the saved mappings. */
export function testConnection(connectionId: string): Promise<Preview> {
  return callApi('POST', `/connections/${connectionId}/test`)
}

/** The same, but with rows that are not saved yet. */
export function previewMappings(connectionId: string, mappings: MappingRow[]): Promise<Preview> {
  return callApi('POST', `/connections/${connectionId}/test`, { mappings })
}

// ---------- Runs ----------

export function startSync(connectionId: number): Promise<{ runId: number }> {
  return callApi('POST', `/connections/${connectionId}/sync`)
}

export function tryAgain(runId: number): Promise<{ runId: number }> {
  return callApi('POST', `/runs/${runId}/retry`)
}

export function getRun(id: string): Promise<Run> {
  return callApi('GET', `/runs/${id}`)
}

export function getRunErrors(runId: string, page: number): Promise<Page<RunError>> {
  return callApi('GET', `/runs/${runId}/errors?page=${page - 1}`)
}

//Browser URL will not change but API request URL changes 
export function getRuns(filters: RunFilters, page: number): Promise<Page<Run>> {
  let url = `/runs?page=${page - 1}`
  if (filters.connectionId) url += `&connectionId=${filters.connectionId}`
  if (filters.trigger) url += `&trigger=${filters.trigger}`
  if (filters.status) url += `&status=${filters.status}`
  if (filters.from) url += `&from=${filters.from}`
  if (filters.to) url += `&to=${filters.to}`
  return callApi('GET', url)
}

// ---------- Used by all the functions above ----------

/** Sends one request with our token. */
async function callApi(method: string, path: string, body?: object) {
  const response = await fetch('/api' + path, {
    method,
    headers: {
      'Content-Type': 'application/json',
      Authorization: 'Bearer ' + sessionStorage.getItem('token'),
    },
    body: JSON.stringify(body),
  })
  if (response.status === 401) {
    logout() // the token is missing or too old
  }
  return readReply(response)
}

/** Gives the data, or throws an error with a message we can show. */
async function readReply(response: Response) {
  // null = no JSON: a delete sends nothing back, or the server is off
  const data = await response.json().catch(() => null)

  if (response.ok) {
    return data
  }
  if (data === null) {
    throw new Error('The server is not working. Try again later')
  }

  let message = data.message
  for (const field in data.fieldErrors) {
    message += `. ${field}: ${data.fieldErrors[field]}`
  }
  throw new Error(message)
}
