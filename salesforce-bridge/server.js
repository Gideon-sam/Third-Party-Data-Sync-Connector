// Lets our app read Salesforce Accounts like any other partner.
// Start it from the project folder: node --env-file=.env salesforce-bridge/server.js
// Then open: http://localhost:9091/accounts?_page=1&_limit=100

const http = require('http');

const PORT = 9091;
// 127.0.0.1 = only this laptop may call it, because it has no login of its own.
// In Docker we set 0.0.0.0, so the backend container can call it. The port stays closed to the outside
const HOST = process.env.HOST || '127.0.0.1';
const { SF_URL, SF_CLIENT_ID, SF_CLIENT_SECRET } = process.env;
const FIELDS = 'Id, Name, BillingCity, Industry, AnnualRevenue';

let token = null; // kept until Salesforce says it is too old

/** Gives Salesforce our ID and secret, and gets a token back. */
async function login() {
  const response = await fetch(SF_URL + '/services/oauth2/token', {
    method: 'POST',
    body: new URLSearchParams({
      grant_type: 'client_credentials',
      client_id: SF_CLIENT_ID,
      client_secret: SF_CLIENT_SECRET,
    }),
  });
  const data = await response.json();
  if (!response.ok) {
    console.error('Salesforce login failed:', data.error, data.error_description);
  }
  token = data.access_token;
}

/** Page 1 = the first 100 accounts, page 2 = the next 100. Salesforce allows this up to 2,000 accounts. */
function askForPage(page, limit) {
  const query = `SELECT ${FIELDS} FROM Account ORDER BY Id LIMIT ${limit} OFFSET ${(page - 1) * limit}`;
  return fetch(SF_URL + '/services/data/v62.0/query?q=' + encodeURIComponent(query), {
    headers: { Authorization: 'Bearer ' + token },
  });
}

async function handle(request, response) {
  const url = new URL(request.url, 'http://localhost');
  if (url.pathname !== '/accounts') {
    return sendJson(response, 404, { message: 'Not found' });
  }
  const page = Number(url.searchParams.get('_page') || 1);
  const limit = Number(url.searchParams.get('_limit') || 100);

  let answer = await askForPage(page, limit);
  if (answer.status === 401) {
    await login(); // no token yet, or it is too old
    answer = await askForPage(page, limit);
  }
  const data = await answer.json();
  if (!answer.ok) {
    console.error('Salesforce replied with', answer.status, data);
    return sendJson(response, answer.status, { message: 'Salesforce replied with ' + answer.status });
  }
  sendJson(response, 200, data.records); // our app wants only the list
}

function sendJson(response, status, body) {
  response.writeHead(status, { 'Content-Type': 'application/json' });
  response.end(JSON.stringify(body));
}

const server = http.createServer((request, response) => {
  handle(request, response).catch((error) => {
    console.error('Could not reach Salesforce:', error.message);
    sendJson(response, 502, { message: 'Could not reach Salesforce' });
  });
});

server.listen(PORT, HOST, () => console.log('Salesforce bridge is ready on port ' + PORT));
