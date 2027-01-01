// The shape of the data our backend sends and expects

export type Run = {
  id: number
  connectionId: number
  trigger: string // MANUAL or SCHEDULED
  status: string // RUNNING, DONE or FAILED
  fetched: number
  created: number
  updated: number
  unchanged: number
  failed: number
  lastPage: number
  attempt: number // failures in a row
  lastError: string | null
  startedAt: string
  finishedAt: string | null
}

/** What we send to add or edit a connection. */
export type ConnectionInput = {
  name: string
  baseUrl: string
  resourcePath: string
  externalKeyField: string
  intervalMinutes: number
  active: boolean
}

/** What we get back: the same fields, plus an ID and the last run. */
export type Connection = ConnectionInput & {
  id: number
  lastSyncAt: string | null // when the last sync ended
  lastRun: Run | null
}

/** One row of the mapping editor. */
export type MappingRow = {
  externalField: string
  localField: string
  transform: string
}

/** One partner record before and after mapping. */
export type Preview = {
  original: object | null
  mapped: object | null
}

/** One bad record of a run. */
export type RunError = {
  externalId: string | null
  message: string
}

export type RunFilters = {
  connectionId: string
  trigger: string
  status: string
  from: string
  to: string
}

/** One page of a list. */
export type Page<T> = {
  content: T[]
  page: { totalPages: number }
}
