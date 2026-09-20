export default function Spinner({ className = 'h-8 w-8' }: { className?: string }) {
  return (
    <div className="flex justify-center items-center h-64">
      <div className={`animate-spin rounded-full border-b-2 border-blue-600 ${className}`} />
    </div>
  );
}
