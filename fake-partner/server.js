// A pretend partner that we can break on purpose. Start it with: node server.js
// Data:     http://localhost:9090/customers?_page=1&_limit=100
// Controls: open these in a browser
//   /control/fail?page=6&times=1&status=500   page 6 fails once
//   /control/slow?ms=12000                    every answer is slow
//   /control/change                           the amounts change, like new data
//   /control/stats                            how many calls we got
//   /control/reset                            everything is normal again

const http = require('http');

const PORT = process.env.PORT || 9090;
const RECORDS = Number(process.env.RECORDS || 5000);
const MAX_CALLS_PER_MINUTE = 60;
const CITIES = ['Chennai', 'Madurai', 'Salem', 'Coimbatore'];

let settings;     // what is broken now
let callTimes;    // when each call of the last minute came
let stats;

function reset() {
  settings = { failPage: 0, failTimes: 0, failStatus: 500, slowMs: 0, extraAmount: 0 };
  callTimes = [];
  stats = { calls: 0, mostCallsInOneMinute: 0, tooManyCalls: 0 };
}

function customer(number) {
  return {
    id: 'C' + number,
    full_name: '  Customer ' + number + ' ',
    contact: { email: 'CUSTOMER' + number + '@EXAMPLE.COM' },
    address: { city: CITIES[number % CITIES.length] },
    company: 'Company ' + (number % 50),
    // Number 7 of every 1000 is bad on purpose
    total: number % 1000 === 7 ? 'abc' : String(number + settings.extraAmount) + '.50',
    since: '2026-01-' + String((number % 28) + 1).padStart(2, '0'),
  };
}

function customers(page, limit) {
  const list = [];
  const first = (page - 1) * limit + 1;
  for (let number = first; number < first + limit && number <= RECORDS; number++) {
    list.push(customer(number));
  }
  return list;
}

function sendJson(response, status, body, headers = {}) {
  response.writeHead(status, { 'Content-Type': 'application/json', ...headers });
  response.end(JSON.stringify(body));
}

function handleCustomers(query, response) {
  const now = Date.now();
  callTimes = callTimes.filter((time) => time > now - 60000);
  callTimes.push(now);
  stats.calls++;
  stats.mostCallsInOneMinute = Math.max(stats.mostCallsInOneMinute, callTimes.length);

  if (callTimes.length > MAX_CALLS_PER_MINUTE) {
    stats.tooManyCalls++;
    return sendJson(response, 429, { message: 'Too many calls' }, { 'Retry-After': '30' });
  }

  const page = Number(query.get('_page') || 1);
  const limit = Number(query.get('_limit') || 100);
  if (page === settings.failPage && settings.failTimes > 0) {
    settings.failTimes--;
    return sendJson(response, settings.failStatus, { message: 'Failing on purpose' });
  }
  sendJson(response, 200, customers(page, limit));
}

function handleControl(action, query, response) {
  if (action === 'fail') {
    settings.failPage = Number(query.get('page') || 1);
    settings.failTimes = Number(query.get('times') || 1);
    settings.failStatus = Number(query.get('status') || 500);
  } else if (action === 'slow') {
    settings.slowMs = Number(query.get('ms') || 0);
  } else if (action === 'change') {
    settings.extraAmount += 1;
  } else if (action === 'reset') {
    reset();
  } else if (action !== 'stats') {
    return sendJson(response, 404, { message: 'Unknown control' });
  }
  sendJson(response, 200, { settings, stats });
}

const server = http.createServer((request, response) => {
  const url = new URL(request.url, 'http://localhost');
  if (url.pathname === '/customers') {
    setTimeout(() => handleCustomers(url.searchParams, response), settings.slowMs);
  } else if (url.pathname.startsWith('/control/')) {
    handleControl(url.pathname.replace('/control/', ''), url.searchParams, response);
  } else {
    sendJson(response, 404, { message: 'Not found' });
  }
});

reset();
server.listen(PORT, () => console.log('Fake partner is ready on port ' + PORT));
