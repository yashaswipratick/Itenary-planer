import { BrowserRouter, Link, Route, Routes } from 'react-router-dom'
import Layout from './components/Layout'
import AdminDestinationPage from './pages/AdminDestinationPage'
import AdminPage from './pages/AdminPage'
import AdminPlacePage from './pages/AdminPlacePage'
import AdminImportPage from './pages/AdminImportPage'
import { SelectionProvider } from './lib/selection'
import DestinationPage from './pages/DestinationPage'
import EditTripPage from './pages/EditTripPage'
import HomePage from './pages/HomePage'
import PlacePage from './pages/PlacePage'
import PlannerPage from './pages/PlannerPage'
import TripPage from './pages/TripPage'
import TripsPage from './pages/TripsPage'

function NotFound() {
  return <div className="panel"><h1>Page not found</h1><Link to="/">Go to destinations</Link></div>
}

export default function App() {
  return (
    <SelectionProvider>
      <BrowserRouter basename={import.meta.env.BASE_URL.replace(/\/$/, '')}>
        <Routes>
          <Route element={<Layout />}>
            <Route index element={<HomePage />} />
            <Route path="destinations/:id" element={<DestinationPage />} />
            <Route path="places/:id" element={<PlacePage />} />
            <Route path="plan/:destinationId" element={<PlannerPage />} />
            <Route path="trips" element={<TripsPage />} />
            <Route path="trips/:id" element={<TripPage />} />
            <Route path="trips/:id/edit" element={<EditTripPage />} />
            <Route path="admin" element={<AdminPage />} />
            <Route path="admin/destinations/new" element={<AdminDestinationPage />} />
            <Route path="admin/destinations/:id" element={<AdminDestinationPage />} />
            <Route path="admin/places/new" element={<AdminPlacePage />} />
            <Route path="admin/places/:id" element={<AdminPlacePage />} />
            <Route path="admin/import" element={<AdminImportPage />} />
            <Route path="*" element={<NotFound />} />
          </Route>
        </Routes>
      </BrowserRouter>
    </SelectionProvider>
  )
}
