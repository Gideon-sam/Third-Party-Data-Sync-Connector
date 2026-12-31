import { Badge } from '@mantine/core'

/** Blue = RUNNING, green = DONE, red = FAILED. */
function StatusBadge({ status }: { status: string }) {
  let color = 'blue'
  if (status === 'DONE') color = 'green'
  if (status === 'FAILED') color = 'red'

  return <Badge color={color}>{status}</Badge>
}

export default StatusBadge
