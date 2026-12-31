import { Button, Container, Group } from '@mantine/core'
import { Link, Navigate, Outlet } from 'react-router-dom'
import { logout } from '../api'

/** The menu at the top of every screen except Login. */
function Layout() {
  //This is the login check for every page: no token means go to Login.
  if (!sessionStorage.getItem('token')) {
    return <Navigate to="/login" />
  }

  return (
    <>
      <Group className="menu">
        <img src="/growfin-logo.png" alt="Growfin" width={80} />
        <Button component={Link} to="/" variant="subtle">
          Dashboard
        </Button>
        <Button component={Link} to="/history" variant="subtle">
          Sync history
        </Button>
        <Button onClick={logout} variant="subtle" color="gray" ml="auto">
          Logout
        </Button>
      </Group>
      <Container size="xl" py="lg">
        <Outlet /> {/* the screen for this URL */}
      </Container>
    </>
  )
}

export default Layout
//ml = margin left
//stuble = no box only text in button
//py="lg" means padding on the top and bottom, size large (20 pixels)