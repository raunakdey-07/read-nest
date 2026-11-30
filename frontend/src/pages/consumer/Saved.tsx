import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { errMsg } from '../../api/client';
import { librariesApi } from '../../api/libraries';
import LibraryCard from '../../components/LibraryCard';
import { Alert, Empty, Loader, PageHeader, toast } from '../../components/ui';
import type { Library } from '../../types';

/** Saved libraries (the ids live in the student's MongoDB document). */
export default function Saved() {
  const [list, setList] = useState<Library[] | null>(null);
  const [error, setError] = useState('');

  useEffect(() => {
    librariesApi.favourites().then(setList).catch((e) => setError(errMsg(e)));
  }, []);

  const remove = async (id: number) => {
    try {
      await librariesApi.toggleFavourite(id);
      setList((l) => (l ?? []).filter((x) => x.id !== id));
      toast('Removed from saved', 'ok');
    } catch (e) {
      setError(errMsg(e));
    }
  };

  return (
    <div>
      <PageHeader title="Saved" subtitle="Libraries you loved, in one place" />
      <Alert>{error}</Alert>
      {!list ? (
        <Loader />
      ) : list.length === 0 ? (
        <Empty icon="heart" title="Nothing saved yet">
          Tap the heart on any library to keep it here.
          <div className="mt12"><Link to="/c" className="btn btn-primary">Explore libraries</Link></div>
        </Empty>
      ) : (
        <div className="lib-grid">
          {list.map((l) => <LibraryCard key={l.id} lib={l} to={`/c/library/${l.id}`} saved onToggleSave={remove} />)}
        </div>
      )}
    </div>
  );
}
