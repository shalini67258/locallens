import { BrowserRouter, Routes, Route } from 'react-router-dom';
import Home from './pages/Home';
import Feed from './pages/Feed';
import PostCreate from './pages/PostCreate';
import Login from './pages/Login';
import Profile from './pages/Profile';
import MemberProfile from './pages/MemberProfile';
import EditPost from './pages/EditPost';
import Trends from './pages/Trends';
import Dashboard from './pages/Dashboard';
import ChatBot from './components/ChatBot';
import AppNav from './components/AppNav';
import LocationGate from './components/LocationGate';
import ArrivalWelcome from './components/ArrivalWelcome';
import FlashToast from './components/FlashToast';

function App() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/" element={<Home />} />
        <Route path="/feed" element={<Feed />} />
        <Route path="/post" element={<PostCreate />} />
        <Route path="/login" element={<Login />} />
        <Route path="/profile" element={<Profile />} />
        <Route path="/member/:memberId" element={<MemberProfile />} />
        <Route path="/edit/:id" element={<EditPost />} />
        <Route path="/trends" element={<Trends />} />
        <Route path="/dashboard" element={<Dashboard />} />
      </Routes>

      {/* floating assistant, available on every page */}
      <ChatBot />

      {/* asks for your location once, then follows you from city to city */}
      <LocationGate />
      <ArrivalWelcome />

      {/* short messages such as "you are the 3rd person to report this" */}
      <FlashToast />

      {/* phone tab bar: Home, Feed, Post, Me */}
      <AppNav />
    </BrowserRouter>
  );
}

export default App;