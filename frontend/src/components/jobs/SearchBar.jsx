import React from 'react';
import { MapPin, RotateCcw, Search } from 'lucide-react';
import Button from '../ui/Button';
import Input from '../ui/Input';

/**
 * SearchBar
 * Light SaaS search inputs for job title and location filters.
 */
const SearchBar = ({
  title,
  location,
  onTitleChange,
  onLocationChange,
  onSearch,
  onReset,
  loading = false,
}) => {
  const handleSubmit = (e) => {
    e?.preventDefault?.();
    onSearch?.();
  };

  return (
    <form onSubmit={handleSubmit} className="w-full space-y-3">
      <div className="grid grid-cols-1 gap-3 md:grid-cols-2">
        <Input
          id="job-title"
          name="title"
          type="text"
          label="Keyword or Role"
          value={title ?? ''}
          onChange={(e) => onTitleChange?.(e?.target?.value)}
          placeholder="Search title, description, company, or skills (e.g. Java, Sahyadri)"
          aria-label="Search jobs by keyword, role, company, or skills"
          leftIcon={<Search className="h-4 w-4" />}
        />

        <Input
          id="job-location"
          name="location"
          type="text"
          label="Location"
          value={location ?? ''}
          onChange={(e) => onLocationChange?.(e?.target?.value)}
          placeholder="City or region (e.g. Bengaluru)"
          aria-label="Location"
          leftIcon={<MapPin className="h-4 w-4" />}
        />
      </div>

      <div className="flex flex-col-reverse gap-2 sm:flex-row sm:items-center sm:justify-end">
        <Button
          type="button"
          variant="outline"
          size="md"
          onClick={() => onReset?.()}
          disabled={loading}
          aria-label="Reset search"
          className="min-h-[40px] w-full sm:w-auto"
        >
          <RotateCcw className="h-4 w-4" aria-hidden="true" />
          <span>Reset</span>
        </Button>

        <Button
          type="submit"
          variant="primary"
          size="md"
          loading={loading}
          disabled={loading}
          aria-label="Search jobs"
          className="min-h-[40px] w-full sm:w-auto"
        >
          {!loading ? <Search className="h-4 w-4" aria-hidden="true" /> : null}
          <span>{loading ? 'Searching...' : 'Search'}</span>
        </Button>
      </div>
    </form>
  );
};

export default React.memo(SearchBar);
