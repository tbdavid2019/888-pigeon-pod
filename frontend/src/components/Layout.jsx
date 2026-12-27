import Header from './Header.jsx';
import { Outlet } from 'react-router-dom';
import '@mantine/core/styles.layer.css';
import 'mantine-datatable/styles.layer.css';
import GlobalPlayer from './GlobalPlayer';
import { usePlayer } from '../context/PlayerContext.jsx';

const Layout = () => {
  const { currentEpisode } = usePlayer();
  const isAudioBarVisible =
    Boolean(currentEpisode) && !currentEpisode?.mediaType?.startsWith('video');

  return (
    <>
      <Header />
      <main style={{ paddingBottom: isAudioBarVisible ? 116 : 0 }}>
        <Outlet />
      </main>
      <GlobalPlayer />
    </>
  );
};

export default Layout;
