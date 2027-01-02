import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { apiInterceptor } from './api.interceptor';
import { errorMessage } from './error-message';
import { SessionService } from './session.service';

const visitor = {
  user: null,
  unread: 0,
  timeZone: 'America/Sao_Paulo',
  csrfHeader: 'X-CSRF-TOKEN',
  csrfToken: 'antes',
};
const ana = {
  id: 1,
  username: 'ana',
  fullName: 'Ana',
  type: 'candidate',
  approved: true,
  admin: false,
  email: 'a@x.com',
};
const tick = () => new Promise((resolve) => setTimeout(resolve));

describe('SessionService', () => {
  let service: SessionService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([apiInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    service = TestBed.inject(SessionService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('envia o token no login e recarrega a sessão', async () => {
    const done = service.login('ana', 'segredo');
    http.expectOne('/api/session').flush(visitor);
    await tick();

    const login = http.expectOne('/api/login');
    expect(login.request.headers.get('X-CSRF-TOKEN')).toBe('antes');
    expect(login.request.headers.get('Accept')).toBe('application/json');
    expect(login.request.body.toString()).toBe('username=ana&password=segredo');
    login.flush('', { status: 204, statusText: 'No Content' });
    await tick();

    http.expectOne('/api/session').flush({ ...visitor, user: ana, csrfToken: 'depois' });
    await done;
    expect(service.user()?.username).toBe('ana');
    expect(service.csrf?.token).toBe('depois');
  });

  it('mostra a mensagem do servidor quando o login falha', async () => {
    const done = service.login('ana', 'errada').catch((e) => errorMessage(e));
    http.expectOne('/api/session').flush(visitor);
    await tick();
    http
      .expectOne('/api/login')
      .flush('{"message":"Usuário ou senha incorretos"}', {
        status: 401,
        statusText: 'Unauthorized',
      });
    await tick();
    http.expectOne('/api/session').flush(visitor);

    expect(await done).toBe('Usuário ou senha incorretos');
    expect(service.user()).toBeNull();
  });
});
