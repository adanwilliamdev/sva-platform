// Roda antes de qualquer import do app: isola os testes do ambiente de desenvolvimento.
process.env.SECRET_KEY = 'test-secret-key';
process.env.NOTIFICATIONS_ENABLED = 'false';
process.env.NODE_ENV = 'test';
process.env.UPLOAD_DIR = './.tmp-test-uploads';
process.env.SQLITE_PATH = ':memory:';
delete process.env.DATABASE_URL;
process.env.BCRYPT_ROUNDS = '4'; // testes rápidos
