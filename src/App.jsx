import { BrowserRouter, Routes, Route } from "react-router-dom";
import DashboardPage from "./pages/DashboardPage";
import CalendarPage from "./pages/CalendarPage";
import NutritionPage from "./pages/NutritionPage";
import InsightsPage from "./pages/InsightsPage";
import InputPage from "./pages/InputPage";
import Navbar from "./components/NavBar";
import SessionExpiredNotice from "./components/SessionExpiredNotice";
import "./App.css";

function App() {
  return (
    <BrowserRouter>
      <Navbar />
      <SessionExpiredNotice />
      <Routes>
        <Route path="/" element={<DashboardPage />} />
        <Route path="/calendar" element={<CalendarPage />} />
        <Route path="/insights" element={<InsightsPage />} />
        <Route path="/nutrition" element={<NutritionPage />} />
        <Route path="/setup" element={<InputPage />} />
      </Routes>
    </BrowserRouter>
  );
}

export default App;

